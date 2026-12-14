package com.college.inventory.security;

import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Re-validates the authenticated user's status and role against the database on every request.
 */
@Component
@RequiredArgsConstructor
public class UserStatusValidationFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof CustomUserDetails details) {
            Optional<User> currentUserOpt = userRepository.findById(details.getUserId());
            boolean valid = currentUserOpt.isPresent()
                && currentUserOpt.get().getStatus() == UserStatus.ACTIVE
                && currentUserOpt.get().getRole() == details.getRole();

            if (!valid) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.sendRedirect("/login?disabled");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}
