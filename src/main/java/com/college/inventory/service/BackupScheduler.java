package com.college.inventory.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BackupScheduler {

    private final BackupService backupService;

    @Scheduled(cron = "${inventory.backup.cron:0 0 2 * * *}")
    public void scheduledDailyBackup() {
        try {
            var files = backupService.runScheduledBackup();
            log.info("Scheduled backup completed: {}", files);
        } catch (Exception e) {
            log.error("Scheduled backup failed: {}", e.getMessage());
        }
    }
}
