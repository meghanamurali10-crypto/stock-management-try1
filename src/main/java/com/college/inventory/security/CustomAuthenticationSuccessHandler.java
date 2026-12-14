package com.college.inventory.security;

import com.college.inventory.entity.User;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.service.AuditService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class CustomAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final AuditService auditService;

    @Override
    public void onAuthenticationSuccess(
        HttpServletRequest request,
        HttpServletResponse response,
        Authentication authentication
    ) throws IOException, ServletException {
        if (authentication.getPrincipal() instanceof CustomUserDetails details) {
            User user = userRepository.findById(details.getUserId()).orElse(null);
            String ip = RequestIpUtils.extractClientIp(request);
            String ua = request.getHeader("User-Agent");
            auditService.logLogin(user, ip, ua, true);
            auditService.logActivity(user, "LOGIN_SUCCESS", "User logged in", ip);
        }
        response.sendRedirect("/dashboard");
    }
}
