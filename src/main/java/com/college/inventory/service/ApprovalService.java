package com.college.inventory.service;

import com.college.inventory.entity.Request;
import com.college.inventory.entity.RequestItem;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.RequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final RequestRepository requestRepository;
    private final RequestService requestService;
    private final NotificationService notificationService;

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public Request decide(
        Long mergedRequestId,
        RequestStatus decision,
        Map<Long, Integer> approvedQuantitiesPerItemId,
        String remarks,
        User currentGsssrUser
    ) {
        if (currentGsssrUser == null || currentGsssrUser.getRole() != Role.GSSSR) {
            throw new UnauthorizedOperationException("Only GSSSR can approve or reject consolidated requests");
        }
        if (decision != RequestStatus.APPROVED_BY_GSSSR
            && decision != RequestStatus.PARTIALLY_APPROVED_BY_GSSSR
            && decision != RequestStatus.REJECTED_BY_GSSSR) {
            throw new BusinessException("Invalid GSSSR decision status: " + decision);
        }

        Request mergedRequest = requestRepository.findById(mergedRequestId)
            .orElseThrow(() -> new ResourceNotFoundException("Merged request not found: " + mergedRequestId));

        if (!mergedRequest.getDepartment().isAdminDepartment()
            || mergedRequest.getStatus() != RequestStatus.CONSOLIDATED_BY_IETW) {
            throw new BusinessException("Request " + mergedRequest.getRequestNo() + " is not awaiting GSSSR approval");
        }

        List<Long> sourceIds = requestService.parseSourceRequestIds(mergedRequest.getSourceRequestIds());
        List<Request> sourceRequests = sourceIds.isEmpty() ? List.of() : requestRepository.findAllById(sourceIds);

        mergedRequest.setApprovedBy(currentGsssrUser);
        if (remarks != null && !remarks.isBlank()) {
            mergedRequest.setRemarks(remarks);
        }

        if (decision == RequestStatus.REJECTED_BY_GSSSR) {
            for (RequestItem line : mergedRequest.getItems()) {
                line.setGsssrApprovedQty(0);
            }
            mergedRequest.setStatus(RequestStatus.REJECTED_BY_GSSSR);

            // Return original requests to PENDING_IETW; departments still see "Pending"
            for (Request source : sourceRequests) {
                source.setStatus(RequestStatus.PENDING_IETW);
            }
            requestRepository.saveAll(sourceRequests);
            Request saved = requestRepository.save(mergedRequest);

            notificationService.notifyRole(
                Role.IETW,
                "Consolidated Indent Rejected",
                "Merged request " + saved.getRequestNo() + " was rejected by GSSSR. Source requests returned to Pending IETW."
            );
            return saved;
        }

        boolean anyPositive = false;
        for (RequestItem line : mergedRequest.getItems()) {
            int maxQty = line.getRequestedQty();
            int approvedQty;
            if (decision == RequestStatus.APPROVED_BY_GSSSR) {
                approvedQty = line.getIetwRecommendedQty() != null ? line.getIetwRecommendedQty() : maxQty;
            } else {
                Integer provided = approvedQuantitiesPerItemId != null
                    ? approvedQuantitiesPerItemId.get(line.getItem().getId())
                    : null;
                if (provided == null) {
                    throw new BusinessException("Approved quantity is required for item " + line.getItem().getCode());
                }
                approvedQty = provided;
            }
            if (approvedQty < 0 || approvedQty > maxQty) {
                throw new BusinessException(
                    "Approved quantity for item " + line.getItem().getCode() + " must be between 0 and " + maxQty
                );
            }
            if (approvedQty > 0) {
                anyPositive = true;
            }
            line.setGsssrApprovedQty(approvedQty);
        }

        if (!anyPositive) {
            throw new BusinessException("At least one item must have a positive approved quantity; otherwise reject the request");
        }

        mergedRequest.setStatus(decision);
        for (Request source : sourceRequests) {
            source.setStatus(decision);
        }
        requestRepository.saveAll(sourceRequests);
        Request saved = requestRepository.save(mergedRequest);

        notificationService.notifyRole(
            Role.IETW,
            "Consolidated Indent " + (decision == RequestStatus.APPROVED_BY_GSSSR ? "Approved" : "Partially Approved"),
            "Merged request " + saved.getRequestNo() + " is ready for distribution and issue."
        );

        Set<Long> notifiedDepts = new LinkedHashSet<>();
        for (Request source : sourceRequests) {
            Long deptId = source.getDepartment().getId();
            if (notifiedDepts.add(deptId)) {
                notificationService.notifyDepartment(
                    deptId,
                    "Stock Request Approved",
                    "Your request " + source.getRequestNo() + " has been approved and is queued for issue."
                );
            }
        }

        return saved;
    }
}
