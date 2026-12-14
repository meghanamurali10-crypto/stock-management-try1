package com.college.inventory.service;

import com.college.inventory.entity.Notification;
import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.NotificationRepository;
import com.college.inventory.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailNotificationService emailNotificationService;

    @Transactional
    public Notification notify(User user, String title, String message) {
        Notification notification = Notification.builder()
            .user(user)
            .title(title)
            .message(message)
            .read(false)
            .build();
        Notification saved = notificationRepository.save(notification);
        emailNotificationService.sendNotificationEmail(user, title, message);
        return saved;
    }

    @Transactional
    public void notifyRole(Role role, String title, String message) {
        List<User> recipients = userRepository.findByRoleAndStatus(role, UserStatus.ACTIVE);
        for (User recipient : recipients) {
            notify(recipient, title, message);
        }
    }

    @Transactional
    public void notifyDepartment(Long departmentId, String title, String message) {
        List<User> recipients = userRepository.findByDepartmentId(departmentId);
        for (User recipient : recipients) {
            if (recipient.getStatus() == UserStatus.ACTIVE) {
                notify(recipient, title, message);
            }
        }
    }

    @Transactional
    public Notification markAsRead(Long notificationId, User currentUser) {
        Notification notification = notificationRepository.findById(notificationId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        if (!notification.getUser().getId().equals(currentUser.getId())) {
            throw new UnauthorizedOperationException("Cannot mark another user's notification as read");
        }
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead(User currentUser) {
        List<Notification> unread = notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(currentUser.getId());
        for (Notification n : unread) {
            n.setRead(true);
        }
        notificationRepository.saveAll(unread);
    }

    @Transactional(readOnly = true)
    public List<Notification> getUnreadNotifications(Long userId) {
        return notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<Notification> getAllNotifications(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public long countUnread(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }
}
