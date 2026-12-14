package com.college.inventory.controller;

import com.college.inventory.repository.ActivityLogRepository;
import com.college.inventory.repository.LoginHistoryRepository;
import com.college.inventory.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/audit")
@PreAuthorize("hasRole('GSSSR')")
@RequiredArgsConstructor
public class AuditController {

    private final ActivityLogRepository activityLogRepository;
    private final LoginHistoryRepository loginHistoryRepository;
    private final UserRepository userRepository;

    @GetMapping
    public String viewAuditLogs(
        @RequestParam(required = false) Long userId,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        Model model
    ) {
        LocalDateTime fromDt = from != null ? from.atStartOfDay() : null;
        LocalDateTime toDt = to != null ? to.atTime(23, 59, 59) : null;

        model.addAttribute("users", userRepository.findAll());
        model.addAttribute("selectedUserId", userId);
        model.addAttribute("fromDate", from);
        model.addAttribute("toDate", to);
        model.addAttribute("activityLogs", activityLogRepository.searchLogs(userId, fromDt, toDt));
        model.addAttribute("loginHistory", loginHistoryRepository.searchLogins(userId, fromDt, toDt));
        return "audit/index";
    }
}
