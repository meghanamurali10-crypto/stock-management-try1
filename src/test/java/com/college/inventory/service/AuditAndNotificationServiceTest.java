package com.college.inventory.service;

import com.college.inventory.entity.ActivityLog;
import com.college.inventory.entity.LoginHistory;
import com.college.inventory.entity.Notification;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.ActivityLogRepository;
import com.college.inventory.repository.LoginHistoryRepository;
import com.college.inventory.repository.NotificationRepository;
import com.college.inventory.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditAndNotificationServiceTest {

    @Mock
    private ActivityLogRepository activityLogRepository;
    @Mock
    private LoginHistoryRepository loginHistoryRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailNotificationService emailNotificationService;

    @InjectMocks
    private AuditService auditService;
    @InjectMocks
    private NotificationService notificationService;

    @Test
    void auditLogsActivityAndLoginWithIp() {
        User user = User.builder().id(1L).username("gsssr").role(Role.GSSSR).build();
        when(activityLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(loginHistoryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ActivityLog act = auditService.logActivity(user, "APPROVE", "Approved CONS-1", "10.0.0.5");
        LoginHistory login = auditService.logLogin(user, "10.0.0.5", "Mozilla/5.0", true);

        assertEquals("10.0.0.5", act.getIpAddress());
        assertTrue(login.isSuccess());
        assertEquals("Mozilla/5.0", login.getUserAgent());
    }

    @Test
    void notificationMarkAsReadChecksOwnership() {
        User owner = User.builder().id(1L).username("u1").build();
        User other = User.builder().id(2L).username("u2").build();
        Notification n = Notification.builder().id(50L).user(owner).title("Hi").message("Msg").read(false).build();

        when(notificationRepository.findById(50L)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(UnauthorizedOperationException.class, () -> notificationService.markAsRead(50L, other));
        Notification read = notificationService.markAsRead(50L, owner);
        assertTrue(read.isRead());
    }
}
