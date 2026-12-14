package com.college.inventory.service;

import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class BackupServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void manualBackupCreatesSqlAndZipAndRejectsPathTraversal() throws Exception {
        Path backupDir = tempDir.resolve("backups");
        Path uploadsDir = tempDir.resolve("uploads");
        Files.createDirectories(uploadsDir);
        Files.writeString(uploadsDir.resolve("sample.txt"), "invoice-data");

        AuditService auditService = mock(AuditService.class);
        BackupService service = new BackupService(auditService);
        ReflectionTestUtils.setField(service, "backupDirPath", backupDir.toString());
        ReflectionTestUtils.setField(service, "uploadsDirPath", uploadsDir.toString());
        ReflectionTestUtils.setField(service, "mysqldumpPath", "nonexistent_mysqldump_cmd");
        ReflectionTestUtils.setField(service, "dbUsername", "root");
        ReflectionTestUtils.setField(service, "dbPassword", "");

        User admin = User.builder().id(1L).username("gsssr").role(Role.GSSSR).build();
        List<String> files = service.createManualBackup(admin, "127.0.0.1");

        assertEquals(2, files.size());
        assertTrue(files.get(0).endsWith(".sql"));
        assertTrue(files.get(1).endsWith(".zip"));
        assertTrue(service.isBackupHealthy());
        assertNotNull(service.getLastSuccessfulBackupTime());

        assertThrows(BusinessException.class, () -> service.readBackupFile("../secret.txt"));
        assertThrows(BusinessException.class, () -> service.readBackupFile("backup.log"));
    }
}
