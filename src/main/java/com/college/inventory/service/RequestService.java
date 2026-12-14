package com.college.inventory.service;

import com.college.inventory.dto.RequestItemInput;
import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.DepartmentRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RequestService {

    private final RequestRepository requestRepository;
    private final DepartmentRepository departmentRepository;
    private final ItemRepository itemRepository;
    private final NotificationService notificationService;

    @Transactional
    @PreAuthorize("hasRole('DEPARTMENT')")
    public Request createRequest(User departmentUser, List<RequestItemInput> itemInputs, String remarks) {
        if (departmentUser == null || departmentUser.getRole() != Role.DEPARTMENT) {
            throw new UnauthorizedOperationException("Only DEPARTMENT users can raise stock requests");
        }
        if (itemInputs == null || itemInputs.isEmpty()) {
            throw new BusinessException("At least one item is required to create a request");
        }

        // Merge duplicate item lines in the same submission
        Map<Long, Integer> mergedQuantities = new LinkedHashMap<>();
        for (RequestItemInput input : itemInputs) {
            if (input.getItemId() == null || input.getQuantity() == null || input.getQuantity() <= 0) {
                throw new BusinessException("Each request item must have a valid item and positive quantity");
            }
            mergedQuantities.merge(input.getItemId(), input.getQuantity(), Integer::sum);
        }

        Request request = Request.builder()
            .requestNo(generateRequestNo("REQ"))
            .department(departmentUser.getDepartment())
            .status(RequestStatus.PENDING_IETW)
            .remarks(remarks)
            .createdBy(departmentUser)
            .build();

        List<RequestItem> requestItems = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : mergedQuantities.entrySet()) {
            Item item = itemRepository.findById(entry.getKey())
                .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + entry.getKey()));
            if (!item.isActive()) {
                throw new BusinessException("Cannot request inactive item: " + item.getCode());
            }
            requestItems.add(RequestItem.builder()
                .request(request)
                .item(item)
                .requestedQty(entry.getValue())
                .issuedQty(0)
                .build());
        }
        request.setItems(requestItems);

        return requestRepository.save(request);
    }

    @Transactional
    @PreAuthorize("hasRole('IETW')")
    public Request consolidateAllPending(User currentIetwUser) {
        if (currentIetwUser == null || currentIetwUser.getRole() != Role.IETW) {
            throw new UnauthorizedOperationException("Only IETW users can consolidate pending requests");
        }

        List<Request> pendingRequests = requestRepository.findPendingRequestsForConsolidation();
        if (pendingRequests.isEmpty()) {
            throw new BusinessException("No pending department requests found to consolidate");
        }

        Department adminDept = departmentRepository.findByIsAdminDepartmentTrue()
            .orElseThrow(() -> new ResourceNotFoundException("ADMIN department is not configured"));

        Map<Long, Item> itemsById = new LinkedHashMap<>();
        Map<Long, Integer> summedQtyByItemId = new LinkedHashMap<>();
        for (Request pending : pendingRequests) {
            for (RequestItem line : pending.getItems()) {
                Long itemId = line.getItem().getId();
                itemsById.putIfAbsent(itemId, line.getItem());
                summedQtyByItemId.merge(itemId, line.getRequestedQty(), Integer::sum);
            }
        }

        if (summedQtyByItemId.isEmpty()) {
            throw new BusinessException("Pending requests contain no items to consolidate");
        }

        String sourceIds = pendingRequests.stream()
            .map(r -> String.valueOf(r.getId()))
            .collect(Collectors.joining(","));

        Request mergedRequest = Request.builder()
            .requestNo(generateRequestNo("CONS"))
            .department(adminDept)
            .status(RequestStatus.CONSOLIDATED_BY_IETW)
            .sourceRequestIds(sourceIds)
            .remarks("Consolidated from " + pendingRequests.size() + " department request(s)")
            .createdBy(currentIetwUser)
            .consolidatedBy(currentIetwUser)
            .build();

        List<RequestItem> mergedLines = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : summedQtyByItemId.entrySet()) {
            int totalQty = entry.getValue();
            mergedLines.add(RequestItem.builder()
                .request(mergedRequest)
                .item(itemsById.get(entry.getKey()))
                .requestedQty(totalQty)
                .ietwRecommendedQty(totalQty)
                .issuedQty(0)
                .build());
        }
        mergedRequest.setItems(mergedLines);

        for (Request pending : pendingRequests) {
            pending.setStatus(RequestStatus.CONSOLIDATED);
        }
        requestRepository.saveAll(pendingRequests);
        Request savedMerged = requestRepository.save(mergedRequest);

        notificationService.notifyRole(
            Role.GSSSR,
            "Consolidated Indent Ready for Approval",
            "Merged request " + savedMerged.getRequestNo() + " (" + pendingRequests.size() + " source requests) awaits GSSSR decision."
        );

        return savedMerged;
    }

    public String getVisibleStatus(Request request, Role viewerRole) {
        if (request == null || request.getStatus() == null) {
            return "";
        }
        if (viewerRole == Role.DEPARTMENT) {
            return request.getStatus().toDepartmentVisibleStatus();
        }
        return request.getStatus().name();
    }

    public List<Long> parseSourceRequestIds(String sourceRequestIds) {
        if (sourceRequestIds == null || sourceRequestIds.isBlank()) {
            return List.of();
        }
        return Arrays.stream(sourceRequestIds.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(Long::valueOf)
            .toList();
    }

    private String generateRequestNo(String prefix) {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return prefix + "-" + datePart + "-" + randomPart;
    }
}
