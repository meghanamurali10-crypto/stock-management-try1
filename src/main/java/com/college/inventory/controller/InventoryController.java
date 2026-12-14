package com.college.inventory.controller;

import com.college.inventory.entity.Item;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.repository.DepartmentInventoryRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.RequestRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.AuditService;
import com.college.inventory.service.StockService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Controller
@RequestMapping("/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final DepartmentInventoryRepository departmentInventoryRepository;
    private final RequestRepository requestRepository;
    private final ItemRepository itemRepository;
    private final UserRepository userRepository;
    private final StockService stockService;
    private final AuditService auditService;

    @GetMapping("/my-stock")
    @PreAuthorize("hasRole('DEPARTMENT')")
    public String myStock(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("inventories", departmentInventoryRepository.findByDepartmentId(principal.getDepartmentId()));
        model.addAttribute("requests", requestRepository.findByDepartmentIdOrderByCreatedAtDesc(principal.getDepartmentId()));
        return "inventory/my-stock";
    }

    @GetMapping("/central")
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public String centralStock(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        model.addAttribute("items", itemRepository.findByActiveTrueOrderByNameAsc());
        List<TransactionType> allowedTypes = principal.getRole() == Role.GSSSR
            ? List.of(TransactionType.INWARD, TransactionType.OUTWARD, TransactionType.RETURN, TransactionType.ADJUSTMENT)
            : List.of(TransactionType.INWARD, TransactionType.RETURN, TransactionType.ADJUSTMENT);
        model.addAttribute("transactionTypes", allowedTypes);
        return "inventory/central";
    }

    @PostMapping("/transactions")
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public String postTransaction(
        @RequestParam Long itemId,
        @RequestParam TransactionType type,
        @RequestParam Integer quantity,
        @RequestParam(required = false) String remarks,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User user = userRepository.findById(principal.getUserId()).orElseThrow();
        var tx = stockService.recordTransaction(itemId, type, quantity, remarks, user);
        auditService.logActivity(user, "STOCK_" + type, "Item " + tx.getItem().getCode() + " qty=" + quantity, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Recorded " + type + " (" + quantity + ") for " + tx.getItem().getCode() + ".");
        return "redirect:/inventory/central";
    }

    @GetMapping("/stock-book/{itemId}")
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public String stockBook(
        @PathVariable Long itemId,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        Model model
    ) {
        Item item = itemRepository.findById(itemId)
            .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + itemId));
        LocalDateTime start = from != null ? from.atStartOfDay() : null;
        LocalDateTime end = to != null ? to.atTime(23, 59, 59) : null;
        model.addAttribute("item", item);
        model.addAttribute("entries", stockService.getStockBook(itemId, start, end));
        model.addAttribute("fromDate", from);
        model.addAttribute("toDate", to);
        return "inventory/stock-book";
    }
}
