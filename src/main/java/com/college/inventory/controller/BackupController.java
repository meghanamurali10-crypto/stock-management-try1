package com.college.inventory.controller;

import com.college.inventory.entity.User;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.BackupService;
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

import java.util.List;

@Controller
@RequestMapping("/admin/backups")
@PreAuthorize("hasRole('GSSSR')")
@RequiredArgsConstructor
public class BackupController {

    private final BackupService backupService;
    private final UserRepository userRepository;

    @GetMapping
    public String listBackups(Model model) {
        model.addAttribute("files", backupService.listBackupFiles());
        model.addAttribute("lastBackupTime", backupService.getLastSuccessfulBackupTime());
        model.addAttribute("backupHealthy", backupService.isBackupHealthy());
        return "backups/index";
    }

    @PostMapping("/create")
    public String createBackup(
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        List<String> files = backupService.createManualBackup(admin, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Backup created: " + String.join(", ", files));
        return "redirect:/admin/backups";
    }

    @GetMapping("/download/{fileName}")
    public ResponseEntity<byte[]> downloadBackup(@PathVariable String fileName) {
        byte[] data = backupService.readBackupFile(fileName);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName)
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(data);
    }

    @PostMapping("/delete/{fileName}")
    public String deleteBackup(
        @PathVariable String fileName,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        backupService.deleteBackupFile(fileName, admin, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Deleted backup " + fileName);
        return "redirect:/admin/backups";
    }
}
