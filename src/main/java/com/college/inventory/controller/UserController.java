package com.college.inventory.controller;

import com.college.inventory.dto.CreateUserRequest;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.repository.DepartmentRepository;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('GSSSR')")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final AuthService authService;

    @GetMapping
    public String listUsers(Model model) {
        model.addAttribute("users", userRepository.findAll());
        return "users/list";
    }

    @GetMapping("/new")
    public String newUserForm(Model model) {
        model.addAttribute("userForm", new CreateUserRequest());
        model.addAttribute("roles", Role.values());
        model.addAttribute("departments", departmentRepository.findAll());
        return "users/form";
    }

    @PostMapping
    public String createUser(
        @Valid @ModelAttribute("userForm") CreateUserRequest form,
        BindingResult bindingResult,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        Model model,
        RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("roles", Role.values());
            model.addAttribute("departments", departmentRepository.findAll());
            return "users/form";
        }
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        try {
            authService.createUser(form, admin, RequestIpUtils.extractClientIp(httpRequest));
            redirectAttributes.addFlashAttribute("successMessage", "User " + form.getUsername() + " created.");
            return "redirect:/admin/users";
        } catch (BusinessException ex) {
            bindingResult.reject("error.user", ex.getMessage());
            model.addAttribute("roles", Role.values());
            model.addAttribute("departments", departmentRepository.findAll());
            return "users/form";
        }
    }

    @PostMapping("/{id}/activate")
    public String activate(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        authService.activateUser(id, admin, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "User activated.");
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/deactivate")
    public String deactivate(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        authService.deactivateUser(id, admin, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "User deactivated.");
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/reset-password")
    public String resetPassword(
        @PathVariable Long id,
        @RequestParam String newPassword,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest httpRequest,
        RedirectAttributes redirectAttributes
    ) {
        User admin = userRepository.findById(principal.getUserId()).orElseThrow();
        authService.resetUserPassword(id, newPassword, admin, RequestIpUtils.extractClientIp(httpRequest));
        redirectAttributes.addFlashAttribute("successMessage", "User password reset.");
        return "redirect:/admin/users";
    }
}
