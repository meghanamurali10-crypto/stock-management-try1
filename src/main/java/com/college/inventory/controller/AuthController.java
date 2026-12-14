package com.college.inventory.controller;

import com.college.inventory.dto.ChangePasswordRequest;
import com.college.inventory.entity.User;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.security.CustomUserDetails;
import com.college.inventory.security.RequestIpUtils;
import com.college.inventory.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;

    @GetMapping("/login")
    public String loginPage() {
        return "auth/login";
    }

    @GetMapping("/change-password")
    public String changePasswordForm(Model model) {
        model.addAttribute("passwordForm", new ChangePasswordRequest());
        return "auth/change-password";
    }

    @PostMapping("/change-password")
    public String changePassword(
        @Valid @ModelAttribute("passwordForm") ChangePasswordRequest form,
        BindingResult bindingResult,
        @AuthenticationPrincipal CustomUserDetails principal,
        HttpServletRequest request,
        RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            return "auth/change-password";
        }
        User currentUser = userRepository.findById(principal.getUserId()).orElseThrow();
        try {
            authService.changePassword(currentUser, form, RequestIpUtils.extractClientIp(request));
            redirectAttributes.addFlashAttribute("successMessage", "Password updated successfully.");
            return "redirect:/change-password";
        } catch (BusinessException ex) {
            bindingResult.reject("error.password", ex.getMessage());
            return "auth/change-password";
        }
    }
}
