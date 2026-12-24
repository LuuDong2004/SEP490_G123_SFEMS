package com.g123.sfems.module.school.inventory;

import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.system.notification.service.NotificationService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Đợt kiểm kê được phát động thì báo cho người lập phiếu kiểm kê ({@code inventory_sessions:write}) của các trường
 * trong đợt. Nghe đồng bộ để thông báo đi cùng giao dịch phát động.
 */
@Component
class CampaignLaunchNotifier {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final NotificationService notifications;
    private final JdbcTemplate jdbc;

    CampaignLaunchNotifier(NotificationService notifications, JdbcTemplate jdbc) {
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    @EventListener
    void on(CampaignLaunched event) {
        // Cùng phạm vi với màn tiến độ (InventoryCampaignService.progress): đợt của Sở áp cho mọi trường.
        List<Long> recipients = jdbc.queryForList("""
                SELECT DISTINCT u.id FROM users u
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN role_permissions rp ON rp.role_id = ur.role_id
                JOIN permissions p ON p.id = rp.permission_id
                JOIN user_schools us ON us.id = u.id
                JOIN schools s ON s.id = us.school_id
                WHERE p.code = 'inventory_sessions:write' AND u.status = 'ACTIVE'
                  AND (? OR s.department_of_education_id = ?)
                """, Long.class, event.cityWide(), event.managingBodyId());
        String title = "Đợt kiểm kê mới: " + event.title();
        String body = "Chốt số liệu ngày %s, nộp biên bản trước ngày %s. Lập phiếu kiểm kê theo đợt này."
                .formatted(event.cutoffDate().format(DAY), event.deadline().format(DAY));
        for (Long recipient : recipients) {
            notifications.notify(NotificationType.INVENTORY_CAMPAIGN, recipient, NotificationLevel.INFO, title, body,
                    "/inventory-sessions");
        }
    }

    /** Sự kiện một đợt kiểm kê vừa được phát động. */
    record CampaignLaunched(Long managingBodyId, boolean cityWide, String title, LocalDate cutoffDate,
            LocalDate deadline) {
    }
}
