package com.college.inventory.service;

import com.college.inventory.dto.ChangePasswordRequest;
import com.college.inventory.dto.CreateUserRequest;
import com.college.inventory.entity.Department;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.DepartmentRepository;
import com.college.inventory.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Transactional
    public void changePassword(User currentUser, ChangePasswordRequest req, String ipAddress) {
        if (!passwordEncoder.matches(req.getCurrentPassword(), currentUser.getPasswordHash())) {
            throw new BusinessException("Current password is incorrect");
        }
        validatePasswordLength(req.getNewPassword());
        if (!req.getNewPassword().equals(req.getConfirmPassword())) {
            throw new BusinessException("New password and confirmation do not match");
        }
        currentUser.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        userRepository.save(currentUser);
        auditService.logActivity(currentUser, "PASSWORD_CHANGED", "User changed own password", ipAddress);
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public User createUser(CreateUserRequest req, User adminUser, String ipAddress) {
        if (adminUser == null || adminUser.getRole() != Role.GSSSR) {
            throw new UnauthorizedOperationException("Only GSSSR can create users");
        }
        if (userRepository.existsByUsername(req.getUsername().trim())) {
            throw new BusinessException("Username already exists: " + req.getUsername());
        }
        if (userRepository.existsByEmail(req.getEmail().trim())) {
            throw new BusinessException("Email already exists: " + req.getEmail());
        }
        validatePasswordLength(req.getPassword());

        Department dept = departmentRepository.findById(req.getDepartmentId())
            .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + req.getDepartmentId()));

        User user = User.builder()
            .username(req.getUsername().trim())
            .passwordHash(passwordEncoder.encode(req.getPassword()))
            .fullName(req.getFullName().trim())
            .email(req.getEmail().trim())
            .role(req.getRole())
            .status(UserStatus.ACTIVE)
            .department(dept)
            .build();
        User saved = userRepository.save(user);
        auditService.logActivity(adminUser, "USER_CREATED", "Created user " + saved.getUsername() + " (" + saved.getRole() + ")", ipAddress);
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public User activateUser(Long userId, User adminUser, String ipAddress) {
        User target = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        target.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.save(target);
        auditService.logActivity(adminUser, "USER_ACTIVATED", "Activated user " + saved.getUsername(), ipAddress);
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public User deactivateUser(Long userId, User adminUser, String ipAddress) {
        User target = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (target.getId().equals(adminUser.getId())) {
            throw new BusinessException("Cannot deactivate your own account");
        }
        target.setStatus(UserStatus.INACTIVE);
        User saved = userRepository.save(target);
        auditService.logActivity(adminUser, "USER_DEACTIVATED", "Deactivated user " + saved.getUsername(), ipAddress);
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public void resetUserPassword(Long userId, String newPassword, User adminUser, String ipAddress) {
        validatePasswordLength(newPassword);
        User target = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        target.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(target);
        auditService.logActivity(adminUser, "USER_PASSWORD_RESET", "Reset password for user " + target.getUsername(), ipAddress);
    }

    private void validatePasswordLength(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new BusinessException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
