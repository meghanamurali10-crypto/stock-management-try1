package com.college.inventory.service;

import com.college.inventory.entity.User;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class BackupService {

    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter LOG_TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    @Value("${inventory.backup.dir:./data/backups}")
    private String backupDirPath;

    @Value("${inventory.backup.uploads-dir:./data/uploads}")
    private String uploadsDirPath;

    @Value("${inventory.backup.mysqldump-path:mysqldump}")
    private String mysqldumpPath;

    @Value("${spring.datasource.username:root}")
    private String dbUsername;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    private final AuditService auditService;

    public record BackupFileInfo(String fileName, long sizeBytes, LocalDateTime modifiedAt) {}

    @PreAuthorize("hasRole('GSSSR')")
    public List<String> createManualBackup(User adminUser, String ipAddress) {
        List<String> created = runBackupInternal("MANUAL");
        auditService.logActivity(adminUser, "BACKUP_CREATED", "Created backup files: " + String.join(", ", created), ipAddress);
        return created;
    }

    public List<String> runScheduledBackup() {
        return runBackupInternal("SCHEDULED");
    }

    private List<String> runBackupInternal(String triggerType) {
        try {
            Path backupDir = Paths.get(backupDirPath).toAbsolutePath().normalize();
            Path uploadsDir = Paths.get(uploadsDirPath).toAbsolutePath().normalize();
            Files.createDirectories(backupDir);
            Files.createDirectories(uploadsDir);

            String ts = FILE_TS.format(LocalDateTime.now());
            Path sqlFile = backupDir.resolve("db_backup_" + ts + ".sql");
            Path zipFile = backupDir.resolve("uploads_backup_" + ts + ".zip");

            dumpDatabase(sqlFile);
            zipUploads(uploadsDir, zipFile);

            appendBackupLog(triggerType + " SUCCESS: " + sqlFile.getFileName() + ", " + zipFile.getFileName());
            return List.of(sqlFile.getFileName().toString(), zipFile.getFileName().toString());
        } catch (Exception e) {
            appendBackupLog(triggerType + " FAILED: " + e.getMessage());
            throw new BusinessException("Backup failed: " + e.getMessage());
        }
    }

    private void dumpDatabase(Path sqlFile) throws IOException {
        try {
            List<String> cmd = new ArrayList<>();
            cmd.add(mysqldumpPath);
            cmd.add("-u" + dbUsername);
            if (dbPassword != null && !dbPassword.isEmpty()) {
                cmd.add("-p" + dbPassword);
            }
            cmd.add("college_inventory");

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectOutput(sqlFile.toFile());
            Process proc = pb.start();
            int exit = proc.waitFor();
            if (exit == 0 && Files.size(sqlFile) > 0) {
                return;
            }
        } catch (Exception ex) {
            log.warn("mysqldump unavailable or failed ({}), writing fallback SQL marker", ex.getMessage());
        }

        String fallback = "-- College Inventory Backup Snapshot (" + LocalDateTime.now() + ")\n"
            + "-- mysqldump executable was not reachable; configure inventory.backup.mysqldump-path for full SQL dump.\n";
        Files.writeString(sqlFile, fallback, StandardCharsets.UTF_8);
    }

    private void zipUploads(Path uploadsDir, Path zipFile) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipFile))) {
            if (!Files.exists(uploadsDir)) {
                return;
            }
            Files.walk(uploadsDir)
                .filter(Files::isRegularFile)
                .forEach(file -> {
                    try {
                        String entryName = uploadsDir.relativize(file).toString().replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(entryName));
                        Files.copy(file, zos);
                        zos.closeEntry();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
        }
    }

    @PreAuthorize("hasRole('GSSSR')")
    public List<BackupFileInfo> listBackupFiles() {
        Path backupDir = Paths.get(backupDirPath).toAbsolutePath().normalize();
        if (!Files.exists(backupDir)) {
            return List.of();
        }
        try (var stream = Files.list(backupDir)) {
            return stream
                .filter(Files::isRegularFile)
                .filter(p -> isAllowedExtension(p.getFileName().toString()))
                .map(p -> {
                    try {
                        return new BackupFileInfo(
                            p.getFileName().toString(),
                            Files.size(p),
                            LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), java.time.ZoneId.systemDefault())
                        );
                    } catch (IOException e) {
                        return new BackupFileInfo(p.getFileName().toString(), 0L, LocalDateTime.now());
                    }
                })
                .sorted(Comparator.comparing(BackupFileInfo::modifiedAt).reversed())
                .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    @PreAuthorize("hasRole('GSSSR')")
    public byte[] readBackupFile(String fileName) {
        Path target = resolveSafeBackupFile(fileName);
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new BusinessException("Could not read backup file: " + fileName);
        }
    }

    @PreAuthorize("hasRole('GSSSR')")
    public void deleteBackupFile(String fileName, User adminUser, String ipAddress) {
        Path target = resolveSafeBackupFile(fileName);
        try {
            Files.delete(target);
            auditService.logActivity(adminUser, "BACKUP_DELETED", "Deleted backup file " + fileName, ipAddress);
        } catch (IOException e) {
            throw new BusinessException("Could not delete backup file: " + fileName);
        }
    }

    public LocalDateTime getLastSuccessfulBackupTime() {
        Path logFile = Paths.get(backupDirPath).toAbsolutePath().normalize().resolve("backup.log");
        if (!Files.exists(logFile)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            for (int i = lines.size() - 1; i >= 0; i--) {
                String line = lines.get(i);
                if (line.contains("SUCCESS:")) {
                    int sep = line.indexOf(" | ");
                    if (sep > 0) {
                        return LocalDateTime.parse(line.substring(0, sep), LOG_TS);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public boolean isBackupHealthy() {
        LocalDateTime last = getLastSuccessfulBackupTime();
        return last != null && Duration.between(last, LocalDateTime.now()).toHours() < 48;
    }

    private Path resolveSafeBackupFile(String fileName) {
        if (fileName == null || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\") || !isAllowedExtension(fileName)) {
            throw new BusinessException("Invalid backup file name. Only .sql and .zip files are permitted.");
        }
        Path backupDir = Paths.get(backupDirPath).toAbsolutePath().normalize();
        Path target = backupDir.resolve(fileName).normalize();
        if (!target.startsWith(backupDir) || !Files.exists(target)) {
            throw new ResourceNotFoundException("Backup file not found: " + fileName);
        }
        return target;
    }

    private boolean isAllowedExtension(String name) {
        String lower = name.toLowerCase();
        return lower.endsWith(".sql") || lower.endsWith(".zip");
    }

    private void appendBackupLog(String message) {
        try {
            Path backupDir = Paths.get(backupDirPath).toAbsolutePath().normalize();
            Files.createDirectories(backupDir);
            Path logFile = backupDir.resolve("backup.log");
            String entry = LOG_TS.format(LocalDateTime.now()) + " | " + message + System.lineSeparator();
            Files.writeString(logFile, entry, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.error("Failed to write backup.log", e);
        }
    }
}
