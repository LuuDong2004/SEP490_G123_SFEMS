package com.g123.sfems.module.system.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.scheduling.JobLock;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Cảnh báo vận hành gửi quản trị viên (HT-TC-18): loại {@code SYSTEM_ALERT}, KHÔNG kèm đường dẫn — màn Tình trạng hệ
 * thống đã bỏ (changelog 289), trước đây thông báo trỏ {@code /system-status} và bấm vào là trang 404.
 */
class CapacityAlertJobTest {

    /** Các màn mà thông báo được phép trỏ tới — cùng danh sách với changelog 318 và route của giao diện. */
    static final Pattern SCREEN = Pattern.compile("^/(purchase-proposals|procurement-plans|equipment-intakes"
            + "|inventory-sessions|inventory-campaigns|equipment-minimum|schools|school-year-profile"
            + "|notification-settings)([/?]|$)");

    @Test
    void operationsWarningIsSystemAlertWithoutLink() {
        SystemStatusService status = mock(SystemStatusService.class);
        NotificationService notifications = mock(NotificationService.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JobLock lock = mock(JobLock.class);
        when(lock.runExclusive(anyString(), any(Duration.class), any(Duration.class), any(Runnable.class)))
                .thenAnswer(inv -> {
                    inv.getArgument(3, Runnable.class).run();
                    return true;
                });
        when(jdbc.queryForList(anyString(), eq(Long.class))).thenReturn(List.of(7L));
        SystemStatusService.Status snapshot = mock(SystemStatusService.Status.class);
        when(snapshot.alerts()).thenReturn(List.of(new SystemStatusService.Alert("warning", "Ổ đĩa còn 8%")));
        when(status.status()).thenReturn(snapshot);

        new CapacityAlertJob(status, mock(BackupService.class), notifications, jdbc, lock, 36, false).check();

        verify(notifications).notify(NotificationType.SYSTEM_ALERT, 7L, NotificationLevel.WARNING,
                "Cảnh báo vận hành", "Ổ đĩa còn 8%", null);
    }

    @Test
    void screenListCoversEveryLinkNotificationsProduce() {
        // Đường dẫn các lát nghiệp vụ tạo ra (VoucherProgressNotifier, CampaignLaunchNotifier, YearStartNotifier…).
        for (String link : List.of("/purchase-proposals/show/1", "/procurement-plans/show/2", "/equipment-intakes/show/3",
                "/inventory-sessions/show/4", "/inventory-sessions", "/inventory-campaigns/show/5", "/equipment-minimum",
                "/schools/show/6", "/school-year-profile?year=7", "/notification-settings")) {
            assertThat(SCREEN.matcher(link).find()).as(link).isTrue();
        }
        assertThat(SCREEN.matcher("/system-status").find()).isFalse();
    }
}
