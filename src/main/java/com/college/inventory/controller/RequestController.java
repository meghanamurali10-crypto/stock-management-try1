package com.college.inventory.controller;

import com.college.inventory.dto.RequestItemInput;
import com.college.inventory.entity.Request;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.ApprovalService;
import com.college.inventory.service.AuditService;
import com.college.inventory.service.ReportService;
import com.college.inventory.service.RequestService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestRepository requestRepository;
    private final ItemRepository itemRepository;
    private final UserRepository userRepository;
    private final RequestService requestService;
    private final ApprovalService approvalService;
    private final ReportService reportService;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasRole('DEPARTMENT')")
    public String myRequests(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        List<Request> requests = requestRepository.findByDepartmentIdOrderByCreatedAtDesc(principal.getDepartmentId());
        model.addAttribute("requests", requests);
        model.addAttribute("requestService", requestService);
        return "requests/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('DEPARTMENT')")
    public String createForm(Model model) {
        model.addAttribute("items", itemRepository.findByActiveTrueOrderByNameAsc());
        return "requests/create";
    }

    @PostMapping
    @PreAuthorize("hasRole('DEPARTMENT')")
    public String createRequest(
        @RequestParam(name = "itemIds", required = false) List<Long> itemIds,
        @RequestParam(name = "quantities", required = false) List<Integer> quantities,
        @RequestParam(required = false) String remarks,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        List<RequestItemInput> inputs = new ArrayList<>();
        if (itemIds != null && quantities != null) {
            int len = Math.min(itemIds.size(), quantities.size());
            for (int i = 0; i < len; i++) {
                if (itemIds.get(i) != null && quantities.get(i) != null && quantities.get(i) > 0) {
                    inputs.add(new RequestItemInput(itemIds.get(i), quantities.get(i)));
                }
            }
        }
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        Request created = requestService.createRequest(user, inputs, remarks);
        auditService.logActivity(user, "REQUEST_CREATED", "Created " + created.getRequestNo(), RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Request " + created.getRequestNo() + " submitted.");
        return "redirect:/requests";
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public String viewDetail(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails principal,
        Model model
    ) {
        Request req = requestRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + id));
        if (principal.getRole() == Role.DEPARTMENT
            && !req.getDepartment().getId().equals(principal.getDepartmentId())) {
            throw new UnauthorizedOperationException("Cannot view another department's request");
        }
        model.addAttribute("req", req);
        model.addAttribute("visibleStatus", requestService.getVisibleStatus(req, principal.getRole()));
        return "requests/detail";
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> downloadPdf(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest
    ) {
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        byte[] pdf = reportService.generateRequestIndentPdf(id, user, RequestIpUtils.extractClientIp(httpRequest));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=indent_" + id + ".pdf")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    @GetMapping("/consolidation")
    @PreAuthorize("hasRole('IETW')")
    public String consolidationDesk(Model model) {
        model.addAttribute("pendingRequests", requestRepository.findPendingRequestsForConsolidation());
        return "requests/consolidation";
    }

    @PostMapping("/consolidate")
    @PreAuthorize("hasRole('IETW')")
    public String consolidateAll(
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User ietwUser = userRepository.findById(principal.getUserId()).orElseThrow();
        Request merged = requestService.consolidateAllPending(ietwUser);
        auditService.logActivity(ietwUser, "REQUEST_CONSOLIDATED", "Consolidated into " + merged.getRequestNo(), RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Consolidated into " + merged.getRequestNo() + " and sent to GSSSR.");
        return "redirect:/requests/consolidation";
    }

    @GetMapping("/approval")
    @PreAuthorize("hasRole('GSSSR')")
    public String approvalDesk(Model model) {
        model.addAttribute("mergedRequests", requestRepository.findMergedRequestsAwaitingGsssrApproval());
        return "requests/approval-list";
    }

    @GetMapping("/approval/{id}")
    @PreAuthorize("hasRole('GSSSR')")
    public String approvalDetail(@PathVariable Long id, Model model) {
        Request merged = requestRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Merged request not found: " + id));
        model.addAttribute("req", merged);
        return "requests/approval-detail";
    }

    @PostMapping("/approval/{id}/decide")
    @PreAuthorize("hasRole('GSSSR')")
    public String decide(
        @PathVariable Long id,
        @RequestParam RequestStatus decision,
        @RequestParam(required = false) String remarks,
        @RequestParam Map<String, String> allParams,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        Map<Long, Integer> approvedMap = new LinkedHashMap<>();
        allParams.forEach((key, value) -> {
            if (key.startsWith("approvedQty_") && value != null && !value.isBlank()) {
                Long itemId = Long.valueOf(key.substring("approvedQty_".length()));
                approvedMap.put(itemId, Integer.valueOf(value.trim()));
            }
        });
        User gsssrUser = userRepository.findById(principal.getUserId()).orElseThrow();
        Request updated = approvalService.decide(id, decision, approvedMap, remarks, gsssrUser);
        auditService.logActivity(gsssrUser, "REQUEST_DECISION", updated.getRequestNo() + " -> " + decision, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Decision " + decision + " saved for " + updated.getRequestNo() + ".");
        return "redirect:/requests/approval";
    }
}
