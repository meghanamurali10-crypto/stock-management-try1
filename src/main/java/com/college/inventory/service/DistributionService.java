package com.college.inventory.service;

import com.college.inventory.dto.DepartmentAllocation;
import com.college.inventory.dto.ItemDistributionPlan;
import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.DepartmentInventoryRepository;
import com.college.inventory.repository.RequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class DistributionService {

    private final RequestRepository requestRepository;
    private final RequestService requestService;
    private final StockService stockService;
    private final DepartmentInventoryRepository departmentInventoryRepository;
    private final NotificationService notificationService;

    /**
     * Computes a proportional whole-number split across source departments using the
     * Largest-Remainder (Hamilton) method:
     *
     * For an item with approved quantity A and department requests q_1..q_k (sum Q = sum(q_i)):
     * 1. If A >= Q, each department receives its full requested quantity q_i.
     * 2. Otherwise (A < Q):
     *    - Exact quota for department i: e_i = (A * q_i) / Q
     *    - Base whole-number allocation: f_i = floor(e_i)
     *    - Remainder: r_i = e_i - f_i (computed in exact integer numerator (A * q_i) % Q to avoid floating-point drift)
     *    - Remaining units R = A - sum(f_i) are assigned +1 each to the R departments with the largest remainders,
     *      breaking ties deterministically by larger requestedQty, then lower departmentId.
     */
    @Transactional(readOnly = true)
    public List<ItemDistributionPlan> computeProposedSplit(
        Request mergedRequest,
        Map<Long, Integer> approvedQuantitiesByItemId
    ) {
        List<Long> sourceIds = requestService.parseSourceRequestIds(mergedRequest.getSourceRequestIds());
        List<Request> sourceRequests = sourceIds.isEmpty() ? List.of() : requestRepository.findAllById(sourceIds);

        List<ItemDistributionPlan> plans = new ArrayList<>();

        for (RequestItem mergedLine : mergedRequest.getItems()) {
            Item item = mergedLine.getItem();
            int remainingToIssue = approvedQuantitiesByItemId != null && approvedQuantitiesByItemId.containsKey(item.getId())
                ? approvedQuantitiesByItemId.get(item.getId())
                : Math.max(0, Optional.ofNullable(mergedLine.getGsssrApprovedQty()).orElse(0) - mergedLine.getIssuedQty());

            List<DepartmentAllocation> allocations = new ArrayList<>();
            for (Request source : sourceRequests) {
                for (RequestItem srcLine : source.getItems()) {
                    if (srcLine.getItem().getId().equals(item.getId())) {
                        int outstanding = Math.max(0, srcLine.getRequestedQty() - srcLine.getIssuedQty());
                        if (outstanding > 0) {
                            allocations.add(DepartmentAllocation.builder()
                                .sourceRequestId(source.getId())
                                .departmentId(source.getDepartment().getId())
                                .departmentCode(source.getDepartment().getCode())
                                .departmentName(source.getDepartment().getName())
                                .requestedQty(outstanding)
                                .allocatedQty(0)
                                .build());
                        }
                    }
                }
            }

            allocateLargestRemainder(remainingToIssue, allocations);

            plans.add(ItemDistributionPlan.builder()
                .itemId(item.getId())
                .itemCode(item.getCode())
                .itemName(item.getName())
                .centralStock(item.getQuantity())
                .approvedQty(remainingToIssue)
                .allocations(allocations)
                .build());
        }

        return plans;
    }

    private void allocateLargestRemainder(int totalApproved, List<DepartmentAllocation> allocations) {
        if (totalApproved <= 0 || allocations.isEmpty()) {
            return;
        }

        int totalRequested = allocations.stream().mapToInt(DepartmentAllocation::getRequestedQty).sum();
        if (totalRequested <= 0) {
            return;
        }

        if (totalApproved >= totalRequested) {
            for (DepartmentAllocation alloc : allocations) {
                alloc.setAllocatedQty(alloc.getRequestedQty());
            }
            return;
        }

        record RemainderRank(int index, long remainderNumerator, int requestedQty, Long departmentId) {}

        int allocatedSum = 0;
        List<RemainderRank> ranks = new ArrayList<>(allocations.size());

        for (int i = 0; i < allocations.size(); i++) {
            DepartmentAllocation alloc = allocations.get(i);
            long product = (long) totalApproved * alloc.getRequestedQty();
            int floorQty = (int) (product / totalRequested);
            long remainderNumerator = product % totalRequested;

            alloc.setAllocatedQty(floorQty);
            allocatedSum += floorQty;
            ranks.add(new RemainderRank(i, remainderNumerator, alloc.getRequestedQty(), alloc.getDepartmentId()));
        }

        int leftover = totalApproved - allocatedSum;
        ranks.sort(Comparator
            .comparingLong(RemainderRank::remainderNumerator).reversed()
            .thenComparing(Comparator.comparingInt(RemainderRank::requestedQty).reversed())
            .thenComparing(RemainderRank::departmentId)
        );

        for (int i = 0; i < leftover && i < ranks.size(); i++) {
            DepartmentAllocation target = allocations.get(ranks.get(i).index());
            target.setAllocatedQty(target.getAllocatedQty() + 1);
        }
    }

    public List<ItemDistributionPlan> adjustSplit(
        List<ItemDistributionPlan> proposedPlans,
        Map<Long, Map<Long, Integer>> overridesByItemAndDept
    ) {
        if (overridesByItemAndDept == null || overridesByItemAndDept.isEmpty()) {
            return proposedPlans;
        }

        for (ItemDistributionPlan plan : proposedPlans) {
            Map<Long, Integer> deptOverrides = overridesByItemAndDept.get(plan.getItemId());
            if (deptOverrides == null) {
                continue;
            }
            int sum = 0;
            for (DepartmentAllocation alloc : plan.getAllocations()) {
                Integer overrideQty = deptOverrides.get(alloc.getDepartmentId());
                if (overrideQty != null) {
                    if (overrideQty < 0) {
                        throw new BusinessException("Allocated quantity cannot be negative for " + alloc.getDepartmentCode());
                    }
                    alloc.setAllocatedQty(overrideQty);
                }
                sum += alloc.getAllocatedQty();
            }
            if (sum > plan.getApprovedQty()) {
                throw new BusinessException(
                    "Adjusted split sum (" + sum + ") exceeds approved quantity (" + plan.getApprovedQty() + ") for item " + plan.getItemCode()
                );
            }
        }
        return proposedPlans;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public Request issueStock(
        Long mergedRequestId,
        List<ItemDistributionPlan> finalPlans,
        User currentIetwUser
    ) {
        if (currentIetwUser == null
            || (currentIetwUser.getRole() != Role.IETW && currentIetwUser.getRole() != Role.GSSSR)) {
            throw new UnauthorizedOperationException("Only IETW or GSSSR can issue distributed stock");
        }

        Request mergedRequest = requestRepository.findById(mergedRequestId)
            .orElseThrow(() -> new ResourceNotFoundException("Merged request not found: " + mergedRequestId));

        if (!mergedRequest.getDepartment().isAdminDepartment()
            || (mergedRequest.getStatus() != RequestStatus.APPROVED_BY_GSSSR
                && mergedRequest.getStatus() != RequestStatus.PARTIALLY_APPROVED_BY_GSSSR
                && mergedRequest.getStatus() != RequestStatus.PARTIALLY_ISSUED)) {
            throw new BusinessException("Request " + mergedRequest.getRequestNo() + " is not eligible for issuing");
        }

        List<Long> sourceIds = requestService.parseSourceRequestIds(mergedRequest.getSourceRequestIds());
        Map<Long, Request> sourceById = new LinkedHashMap<>();
        for (Request src : requestRepository.findAllById(sourceIds)) {
            sourceById.put(src.getId(), src);
        }

        Map<Long, RequestItem> mergedLineByItemId = new LinkedHashMap<>();
        for (RequestItem line : mergedRequest.getItems()) {
            mergedLineByItemId.put(line.getItem().getId(), line);
        }

        Set<Long> issuedDeptIds = new LinkedHashSet<>();
        boolean anyIssued = false;

        for (ItemDistributionPlan plan : finalPlans) {
            RequestItem mergedLine = mergedLineByItemId.get(plan.getItemId());
            if (mergedLine == null) {
                continue;
            }
            int approvedTotal = Optional.ofNullable(mergedLine.getGsssrApprovedQty()).orElse(0);
            int planSum = plan.getAllocations().stream().mapToInt(DepartmentAllocation::getAllocatedQty).sum();
            if (mergedLine.getIssuedQty() + planSum > approvedTotal) {
                throw new BusinessException(
                    "Issue quantity exceeds approved quantity for item " + mergedLine.getItem().getCode()
                );
            }

            for (DepartmentAllocation alloc : plan.getAllocations()) {
                int qtyToIssue = alloc.getAllocatedQty() == null ? 0 : alloc.getAllocatedQty();
                if (qtyToIssue <= 0) {
                    continue;
                }
                anyIssued = true;
                issuedDeptIds.add(alloc.getDepartmentId());

                stockService.recordSystemOutwardForIssue(
                    plan.getItemId(),
                    qtyToIssue,
                    "Issued against " + mergedRequest.getRequestNo() + " to " + alloc.getDepartmentCode(),
                    currentIetwUser
                );

                Request sourceReq = sourceById.get(alloc.getSourceRequestId());
                if (sourceReq == null) {
                    throw new ResourceNotFoundException("Source request not found: " + alloc.getSourceRequestId());
                }

                DepartmentInventoryId invId = new DepartmentInventoryId(alloc.getDepartmentId(), plan.getItemId());
                DepartmentInventory deptInv = departmentInventoryRepository.findById(invId)
                    .orElseGet(() -> DepartmentInventory.builder()
                        .id(invId)
                        .department(sourceReq.getDepartment())
                        .item(mergedLine.getItem())
                        .quantity(0)
                        .build());
                deptInv.setQuantity(deptInv.getQuantity() + qtyToIssue);
                departmentInventoryRepository.save(deptInv);

                mergedLine.setIssuedQty(mergedLine.getIssuedQty() + qtyToIssue);
                for (RequestItem srcLine : sourceReq.getItems()) {
                    if (srcLine.getItem().getId().equals(plan.getItemId())) {
                        srcLine.setIssuedQty(srcLine.getIssuedQty() + qtyToIssue);
                    }
                }
            }
        }

        if (!anyIssued) {
            throw new BusinessException("No positive quantities were specified for issue");
        }

        boolean fullyIssued = mergedRequest.getItems().stream()
            .allMatch(li -> li.getIssuedQty() >= Optional.ofNullable(li.getGsssrApprovedQty()).orElse(0));

        RequestStatus finalStatus = fullyIssued ? RequestStatus.ISSUED : RequestStatus.PARTIALLY_ISSUED;
        mergedRequest.setStatus(finalStatus);

        for (Request sourceReq : sourceById.values()) {
            boolean sourceFullyIssued = sourceReq.getItems().stream()
                .allMatch(li -> li.getIssuedQty() >= li.getRequestedQty());
            sourceReq.setStatus(sourceFullyIssued ? RequestStatus.ISSUED : finalStatus);
        }

        requestRepository.saveAll(sourceById.values());
        Request saved = requestRepository.save(mergedRequest);

        for (Long deptId : issuedDeptIds) {
            notificationService.notifyDepartment(
                deptId,
                "Stock Issued",
                "Approved items from indent " + saved.getRequestNo() + " have been issued to your department inventory."
            );
        }

        return saved;
    }
}
