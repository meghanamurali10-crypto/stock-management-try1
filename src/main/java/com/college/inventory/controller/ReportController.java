package com.college.inventory.controller;

import com.college.inventory.entity.User;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.ExcelCsvService;
import com.college.inventory.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/reports")
@PreAuthorize("hasRole('GSSSR')")
@RequiredArgsConstructor
public class ReportController {

    private final ItemRepository itemRepository;
    private final UserRepository userRepository;
    private final ReportService reportService;
    private final ExcelCsvService excelCsvService;

    @GetMapping
    public String reportsPage(Model model) {
        model.addAttribute("items", itemRepository.findAll());
        return "reports/index";
    }

    @GetMapping("/stock-book/pdf")
    public ResponseEntity<byte[]> stockBookPdf(
        @RequestParam Long itemId,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest
    ) {
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        LocalDateTime start = from != null ? from.atStartOfDay() : null;
        LocalDateTime end = to != null ? to.atTime(23, 59, 59) : null;
        byte[] pdf = reportService.generateStockBookPdf(itemId, start, end, user, RequestIpUtils.extractClientIp(httpRequest));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=stock_book_" + itemId + ".pdf")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    @GetMapping("/monthly/pdf")
    public ResponseEntity<byte[]> monthlyPdf(
        @RequestParam(defaultValue = "current") String preset,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest
    ) {
        LocalDate now = LocalDate.now();
        LocalDate startDate;
        LocalDate endDate = now;
        String label;

        switch (preset) {
            case "3m" -> { startDate = now.minusMonths(3).withDayOfMonth(1); label = "Last 3 Months"; }
            case "6m" -> { startDate = now.minusMonths(6).withDayOfMonth(1); label = "Last 6 Months"; }
            case "custom" -> {
                startDate = from != null ? from : now.withDayOfMonth(1);
                endDate = to != null ? to : now;
                label = "Custom Range";
            }
            default -> { startDate = now.withDayOfMonth(1); label = "Current Month"; }
        }

        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        byte[] pdf = reportService.generateMonthlyReportPdf(
            startDate.atStartOfDay(),
            endDate.atTime(23, 59, 59),
            label,
            user,
            RequestIpUtils.extractClientIp(httpRequest)
        );
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=monthly_report.pdf")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    @GetMapping("/import-export-logs/pdf")
    public ResponseEntity<byte[]> importExportLogsPdf(
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest
    ) {
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        byte[] pdf = reportService.generateImportExportLogPdf(user, RequestIpUtils.extractClientIp(httpRequest));
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=import_export_logs.pdf")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }

    @PostMapping("/import-items")
    public String importItems(
        @RequestParam("file") MultipartFile file,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        int count = excelCsvService.importItems(file, user, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Imported " + count + " item(s) successfully.");
        return "redirect:/reports";
    }

    @GetMapping("/export/{type}")
    public ResponseEntity<byte[]> exportTabular(
        @PathVariable String type,
        @RequestParam(defaultValue = "xlsx") String format
    ) {
        byte[] data = switch (type.toLowerCase()) {
            case "stock" -> excelCsvService.exportStock(format);
            case "categories" -> excelCsvService.exportCategories(format);
            case "requests" -> excelCsvService.exportRequests(format);
            default -> throw new IllegalArgumentException("Unsupported export type: " + type);
        };
        String ext = "csv".equalsIgnoreCase(format) ? "csv" : "xlsx";
        MediaType mediaType = "csv".equalsIgnoreCase(format)
            ? MediaType.TEXT_PLAIN
            : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + type + "." + ext)
            .contentType(mediaType)
            .body(data);
    }
}
