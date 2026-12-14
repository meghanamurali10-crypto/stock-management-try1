package com.college.inventory.security;

import com.college.inventory.entity.User;
import com.college.inventory.repository.UserRepository;
import com.college.inventory.service.AuditService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

    private final UserRepository userRepository;
    private final AuditService auditService;

    @Override
    public void onAuthenticationFailure(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException exception
    ) throws IOException, ServletException {
        String username = request.getParameter("username");
        User user = (username != null) ? userRepository.findByUsername(username).orElse(null) : null;
        String ip = RequestIpUtils.extractClientIp(request);
        String ua = request.getHeader("User-Agent");
        auditService.logLogin(user, ip, ua, false);
        response.sendRedirect("/login?error");
    }
}
