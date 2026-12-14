package com.college.inventory.controller;

import com.college.inventory.dto.ItemDistributionPlan;
import com.college.inventory.entity.Request;
import com.college.inventory.entity.User;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.repository.RequestRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.AuditService;
import com.college.inventory.service.DistributionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/distribution")
@PreAuthorize("hasRole('IETW')")
@RequiredArgsConstructor
public class DistributionController {

    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final DistributionService distributionService;
    private final AuditService auditService;

    @GetMapping
    public String listApproved(Model model) {
        model.addAttribute("requests", requestRepository.findApprovedRequestsAwaitingDistribution());
        return "distribution/list";
    }

    @GetMapping("/{id}")
    public String distributionDesk(@PathVariable Long id, Model model) {
        Request merged = requestRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Merged request not found: " + id));
        List<ItemDistributionPlan> plans = distributionService.computeProposedSplit(merged, null);
        model.addAttribute("req", merged);
        model.addAttribute("plans", plans);
        return "distribution/detail";
    }

    @PostMapping("/{id}/issue")
    public String issueStock(
        @PathVariable Long id,
        @RequestParam Map<String, String> allParams,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        Request merged = requestRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Merged request not found: " + id));
        List<ItemDistributionPlan> plans = distributionService.computeProposedSplit(merged, null);

        Map<Long, Map<Long, Integer>> overrides = new LinkedHashMap<>();
        allParams.forEach((key, value) -> {
            if (key.startsWith("alloc_") && value != null && !value.isBlank()) {
                String[] parts = key.split("_");
                if (parts.length == 3) {
                    Long itemId = Long.valueOf(parts[1]);
                    Long deptId = Long.valueOf(parts[2]);
                    overrides.computeIfAbsent(itemId, k -> new LinkedHashMap<>()).put(deptId, Integer.valueOf(value.trim()));
                }
            }
        });

        distributionService.adjustSplit(plans, overrides);
        User ietwUser = userRepository.findById(principal.getUserId()).orElseThrow();
        Request issued = distributionService.issueStock(id, plans, ietwUser);

        auditService.logActivity(ietwUser, "STOCK_ISSUED", "Issued stock for " + issued.getRequestNo() + " (" + issued.getStatus() + ")", RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Stock issued for " + issued.getRequestNo() + " (" + issued.getStatus() + ").");
        return "redirect:/distribution";
    }
}
