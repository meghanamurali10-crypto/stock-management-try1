package com.college.inventory.controller;

import com.college.inventory.entity.Category;
import com.college.inventory.entity.Item;
import com.college.inventory.entity.User;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.repository.CategoryRepository;
import com.college.inventory.repository.ItemRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Controller
@RequestMapping("/items")
@RequiredArgsConstructor
public class ItemController {

    private final ItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @GetMapping
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public String listItems(Model model) {
        model.addAttribute("items", itemRepository.findAll());
        return "items/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('GSSSR')")
    public String newItemForm(Model model) {
        model.addAttribute("item", new Item());
        model.addAttribute("categories", categoryRepository.findAll());
        return "items/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('GSSSR')")
    public String editItemForm(@PathVariable Long id, Model model) {
        Item item = itemRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
        model.addAttribute("item", item);
        model.addAttribute("categories", categoryRepository.findAll());
        return "items/form";
    }

    @PostMapping
    @PreAuthorize("hasRole('GSSSR')")
    public String saveItem(
        @RequestParam(required = false) Long id,
        @RequestParam String code,
        @RequestParam String name,
        @RequestParam Long categoryId,
        @RequestParam String unit,
        @RequestParam BigDecimal price,
        @RequestParam(defaultValue = "0") Integer minStock,
        @RequestParam(required = false) String location,
        @RequestParam(required = false) String description,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        Category category = categoryRepository.findById(categoryId)
            .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + categoryId));
        BigDecimal scaledPrice = price.setScale(2, RoundingMode.HALF_UP);

        Item item;
        if (id != null) {
            item = itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
        } else {
            if (itemRepository.findByCode(code.trim()).isPresent()) {
                throw new BusinessException("Item code already exists: " + code);
            }
            item = new Item();
            item.setQuantity(0);
            item.setActive(true);
        }

        item.setCode(code.trim());
        item.setName(name.trim());
        item.setCategory(category);
        item.setUnit(unit.trim());
        item.setPrice(scaledPrice);
        item.setMinStock(Math.max(0, minStock));
        item.setLocation(location);
        item.setDescription(description);
        Item saved = itemRepository.save(item);

        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        auditService.logActivity(admin, id == null ? "ITEM_CREATED" : "ITEM_UPDATED", "Item " + saved.getCode(), RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Item " + saved.getCode() + " saved.");
        return "redirect:/items";
    }

    @PostMapping("/{id}/toggle-active")
    @PreAuthorize("hasRole('GSSSR')")
    public String toggleActive(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        Item item = itemRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + id));
        item.setActive(!item.isActive());
        itemRepository.save(item);
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        auditService.logActivity(admin, "ITEM_TOGGLED", "Item " + item.getCode() + " active=" + item.isActive(), RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Item " + item.getCode() + " status updated.");
        return "redirect:/items";
    }
}
