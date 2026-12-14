package com.college.inventory.service;

import com.college.inventory.entity.ActivityLog;
import com.college.inventory.entity.LoginHistory;
import com.college.inventory.entity.User;
import com.college.inventory.repository.ActivityLogRepository;
import com.college.inventory.repository.LoginHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final ActivityLogRepository activityLogRepository;
    private final LoginHistoryRepository loginHistoryRepository;

    @Transactional
    public ActivityLog logActivity(User user, String action, String details, String ipAddress) {
        ActivityLog log = ActivityLog.builder()
            .user(user)
            .action(action)
            .details(details)
            .ipAddress(ipAddress)
            .build();
        return activityLogRepository.save(log);
    }

    @Transactional
    public LoginHistory logLogin(User user, String ipAddress, String userAgent, boolean success) {
        LoginHistory history = LoginHistory.builder()
            .user(user)
            .ipAddress(ipAddress)
            .userAgent(userAgent)
            .success(success)
            .build();
        return loginHistoryRepository.save(history);
    }
}
