package com.college.inventory.service;

import com.college.inventory.entity.User;

public interface EmailNotificationService {
    void sendNotificationEmail(User recipient, String subject, String body);
}
