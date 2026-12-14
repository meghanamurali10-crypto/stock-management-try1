package com.college.inventory.controller;

import com.college.inventory.dto.MonthlyStockSummary;
import com.college.inventory.entity.Request;
import com.college.inventory.entity.enums.RequestStatus;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.repository.DepartmentInventoryRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.service.BackupService;
import com.college.inventory.service.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final ItemRepository itemRepository;
    private final RequestRepository requestRepository;
    private final DepartmentInventoryRepository departmentInventoryRepository;
    private final StockService stockService;
    private final BackupService backupService;

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    @PreAuthorize("isAuthenticated()")
    public String dashboard(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @AuthenticationPrincipal CustomUserDetails principal,
        Model model
    ) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(30);
        LocalDateTime startDt = start.atStartOfDay();
        LocalDateTime endDt = end.atTime(23, 59, 59);

        model.addAttribute("fromDate", start);
        model.addAttribute("toDate", end);

        if (principal.getRole() == Role.DEPARTMENT) {
            List<Request> myRequests = requestRepository.findByDepartmentIdOrderByCreatedAtDesc(principal.getDepartmentId());
            long pendingCount = myRequests.stream()
                .filter(r -> "Pending".equals(r.getStatus().toDepartmentVisibleStatus()))
                .count();
            long issuedCount = myRequests.stream()
                .filter(r -> r.getStatus() == RequestStatus.ISSUED || r.getStatus() == RequestStatus.PARTIALLY_ISSUED)
                .count();
            model.addAttribute("deptRequestsCount", myRequests.size());
            model.addAttribute("deptPendingCount", pendingCount);
            model.addAttribute("deptIssuedCount", issuedCount);
            model.addAttribute("deptStockCount", departmentInventoryRepository.findByDepartmentId(principal.getDepartmentId()).size());
        } else {
            model.addAttribute("totalActiveItems", itemRepository.findByActiveTrueOrderByNameAsc().size());
            model.addAttribute("lowStockCount", itemRepository.findLowStockItems().size());
            model.addAttribute("pendingConsolidationCount", requestRepository.findPendingRequestsForConsolidation().size());
            model.addAttribute("awaitingApprovalCount", requestRepository.findMergedRequestsAwaitingGsssrApproval().size());
            model.addAttribute("awaitingDistributionCount", requestRepository.findApprovedRequestsAwaitingDistribution().size());

            List<MonthlyStockSummary> trend = stockService.getRangeReport(startDt, endDt);
            model.addAttribute("trendSummaries", trend);
        }

        if (principal.getRole() == Role.GSSSR) {
            model.addAttribute("lastBackupTime", backupService.getLastSuccessfulBackupTime());
            model.addAttribute("backupHealthy", backupService.isBackupHealthy());
        }

        return "dashboard/index";
    }
}
