package com.college.inventory.service;

import com.college.inventory.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class StubEmailNotificationService implements EmailNotificationService {

    @Value("${inventory.notifications.email.enabled:false}")
    private boolean emailEnabled;

    @Override
    public void sendNotificationEmail(User recipient, String subject, String body) {
        if (!emailEnabled || recipient == null || recipient.getEmail() == null) {
            return;
        }
        // Stub hook: replace with JavaMailSender implementation when SMTP is configured.
        log.info("[EMAIL-STUB] To={}, Subject={}", recipient.getEmail(), subject);
    }
}
