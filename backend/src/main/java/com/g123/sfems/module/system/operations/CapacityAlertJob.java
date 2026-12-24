package com.g123.sfems.module.system.operations;

import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.scheduling.JobLock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Các việc vận hành theo lịch, giờ mặc định:
 * <ul>
 *   <li>01:30 sao lưu cơ sở dữ liệu, lỗi thì báo quản trị viên</li>
 *   <li>mỗi 6 giờ xét sao lưu bù nếu bản gần nhất đã quá hạn</li>
 *   <li>06:00 xét ổ đĩa, dung lượng, tuổi bản sao lưu và báo quản trị viên</li>
 * </ul>
 * Chạy nhiều node thì {@link JobLock} bảo đảm mỗi lượt chỉ một node làm.
 */
@Component
public class CapacityAlertJob {

    private static final Logger log = LoggerFactory.getLogger(CapacityAlertJob.class);

    private final SystemStatusService status;
    private final BackupService backups;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;
    private final JobLock lock;
    private final Duration maxBackupAge;
    private final boolean catchUp;

    public CapacityAlertJob(SystemStatusService status, BackupService backups, NotificationService notifications,
            JdbcTemplate jdbc, JobLock lock, @Value("${app.backup.max-age-hours:36}") long maxBackupAgeHours,
            @Value("${app.backup.catch-up:true}") boolean catchUp) {
        this.status = status;
        this.backups = backups;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.lock = lock;
        this.maxBackupAge = Duration.ofHours(maxBackupAgeHours);
        this.catchUp = catchUp;
    }

    @Scheduled(cron = "${app.backup.cron:0 30 1 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void backup() {
        lock.runExclusive("backup", Duration.ofHours(3), Duration.ofMinutes(10), () -> {
            BackupService.Result result = backups.run();
            if (!result.success()) {
                log.error("Sao lưu theo lịch thất bại: {}", result.message());
                notifyAdmins(NotificationLevel.ERROR, "Sao lưu dữ liệu thất bại", result.message());
            }
        });
    }

    /** Lịch 01:30 chỉ chạy khi máy đang bật. Bản gần nhất quá hạn thì sao lưu bù, dùng chung khoá với lượt 01:30. */
    @Scheduled(initialDelayString = "${app.backup.catch-up-delay:PT5M}", fixedDelayString = "PT6H")
    public void catchUp() {
        if (!catchUp) {
            return;
        }
        Instant last = backups.list().stream().map(BackupService.BackupFile::createdAt)
                .max(Instant::compareTo).orElse(null);
        if (last == null || last.isBefore(Instant.now().minus(maxBackupAge))) {
            log.info("Bản sao lưu gần nhất {} quá {} giờ — sao lưu bù", last, maxBackupAge.toHours());
            backup();
        }
    }

    @Scheduled(cron = "${app.capacity.check-cron:0 0 6 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void check() {
        lock.runExclusive("capacity-check", Duration.ofMinutes(30), Duration.ofMinutes(5), () -> {
            for (SystemStatusService.Alert alert : status.status().alerts()) {
                notifyAdmins("destructive".equals(alert.level()) ? NotificationLevel.ERROR : NotificationLevel.WARNING,
                        "Cảnh báo vận hành", alert.message());
            }
        });
    }

    /**
     * Báo mọi quản trị viên đang hoạt động. Không kèm đường dẫn vì chi tiết đã nằm trong nội dung. Mỗi thông báo là một giao dịch
     * riêng, lỗi với một người thì người khác vẫn nhận được.
     */
    private void notifyAdmins(NotificationLevel level, String title, String body) {
        List<Long> admins = jdbc.queryForList("""
                SELECT DISTINCT u.id FROM users u
                JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'ADMIN' AND u.status = 'ACTIVE'""", Long.class);
        for (Long id : admins) {
            try {
                notifications.notify(NotificationType.SYSTEM_ALERT, id, level, title, body, null);
            } catch (RuntimeException e) {
                log.warn("Không báo được quản trị viên {}: {}", id, e.getMessage());
            }
        }
    }
}
