package com.college.inventory.controller;

import com.college.inventory.entity.Category;
import com.college.inventory.entity.User;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.repository.CategoryRepository;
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

@Controller
@RequestMapping("/categories")
@PreAuthorize("hasRole('GSSSR')")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("categories", categoryRepository.findAll());
        return "categories/list";
    }

    @PostMapping
    public String create(
        @RequestParam String code,
        @RequestParam String name,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        if (categoryRepository.findByCode(code.trim()).isPresent()) {
            throw new BusinessException("Category code already exists: " + code);
        }
        Category saved = categoryRepository.save(Category.builder()
            .code(code.trim().toUpperCase())
            .name(name.trim())
            .build());
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        auditService.logActivity(admin, "CATEGORY_CREATED", "Category " + saved.getCode(), RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "Category " + saved.getName() + " created.");
        return "redirect:/categories";
    }
}
