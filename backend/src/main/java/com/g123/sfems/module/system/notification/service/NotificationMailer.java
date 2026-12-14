package com.g123.sfems.module.system.notification.service;

import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.security.user.service.PasswordResetService;
import com.g123.sfems.shared.data.rls.RowSecurityDataSource;
import com.g123.sfems.shared.mail.MailContent;
import com.g123.sfems.shared.mail.MailService;
import com.g123.sfems.shared.scheduling.JobLock;
import com.g123.sfems.shared.web.portal.Portal;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;


/**
 * Gửi email thông báo sau khi thông báo đã commit, nếu loại đó được bật email toàn hệ thống, người nhận cũng bật và tài khoản
 * đang hoạt động. Kết quả gửi, kể cả bỏ qua vì thiếu địa chỉ thư hay máy chủ thư, ghi ở {@code notification_emails}.
 *
 * <p>Gửi trên luồng riêng để máy chủ thư chậm không giữ yêu cầu của người dùng. Thư lỗi được thử lại sau {@link #RETRY_AFTER},
 * tối đa {@link #MAX_ATTEMPTS} lần gửi, còn lỗi thì báo quản trị viên mỗi ngày một lần. Thư còn trong hàng đợi lúc ứng dụng
 * dừng cũng được gửi ở lượt thử lại.
 *
 * <p>Trước khi gửi phải nhận thư bằng cách tăng {@code attempts}, nên một thư không bị hai node cùng gửi.
 */
@Component
public class NotificationMailer {

    private static final Logger log = LoggerFactory.getLogger(NotificationMailer.class);
    static final int MAX_ATTEMPTS = 2;
    static final Duration RETRY_AFTER = Duration.ofMinutes(5);
    /** Thư đã nhận gửi quá lâu mà không có kết quả là node đã dừng giữa chừng. Không gửi lại vì có thể thư đã đi. */
    static final Duration SEND_LIMIT = Duration.ofHours(1);
    /** Thư chưa gửi mà cũ hơn mức này thì bỏ. */
    static final Duration PENDING_LIMIT = Duration.ofDays(1);
    static final String FAILURE_ALERT = "Gửi email thông báo bị lỗi";

    private record Mail(long id, String email, NotificationType type, NotificationLevel level, String title,
            String body, String link, UserType userType) {
    }

    /** Thư cần gửi lại và số lần đã gửi lúc chọn. */
    private record Due(long id, int attempts) {
    }

    private final JdbcTemplate jdbc;
    private final MailService mail;
    private final NotificationSettingsService settings;
    private final NotificationService notifications;
    private final JobLock lock;
    private final String frontendUrl;
    private final ExecutorService executor;

    public NotificationMailer(JdbcTemplate jdbc, MailService mail, NotificationSettingsService settings,
            @Lazy NotificationService notifications, JobLock lock,
            @Value("${app.frontend-url:http://localhost:5555}") String frontendUrl,
            @Value("${app.notifications.mail-async:true}") boolean async) {
        this.jdbc = jdbc;
        this.mail = mail;
        this.settings = settings;
        this.notifications = notifications;
        this.lock = lock;
        // Dùng StringUtils thay cho regex "/+$" vì regex này chậm trên dãy "/" dài.
        this.frontendUrl = StringUtils.trimTrailingCharacter(frontendUrl, '/');
        this.executor = async ? Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "notification-mail");
            t.setDaemon(true);
            return t;
        }) : null;
    }

    @PreDestroy
    void stop() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRaised(NotificationRaised raised) {
        if (!raised.email()) {
            return;
        }
        try {
            // Người nhận thường khác người gây ra sự kiện nên đọc tài khoản người nhận không theo phạm vi của người gọi.
            Long emailId = RowSecurityDataSource.unscoped(() -> decide(raised.id()));
            if (emailId != null) {
                dispatch(emailId);
            }
        } catch (RuntimeException e) {
            // Thông báo trên hệ thống đã lưu, lỗi thư không được ảnh hưởng tới nghiệp vụ.
            log.warn("Không xếp được thư cho thông báo {}: {}", raised.id(), e.getMessage());
        }
    }

    /** Quyết định có gửi không. Trả id dòng {@code notification_emails} cần gửi, hoặc null. */
    Long decide(long notificationId) {
        List<Object[]> rows = jdbc.query("""
                SELECT n.type, n.recipient_id, u.email, u.status FROM notifications n JOIN users u ON u.id = n.recipient_id
                WHERE n.id = ?""", (rs, i) -> new Object[] {rs.getString(1), rs.getLong(2), rs.getString(3),
                        rs.getString(4)}, notificationId);
        if (rows.isEmpty()) {
            return null;
        }
        Object[] r = rows.getFirst();
        NotificationType type = parse((String) r[0]);
        long recipient = (Long) r[1];
        String email = (String) r[2];
        if (!settings.setting(type).emailEnabled() || !settings.wantsEmail(recipient, type)
                || !"ACTIVE".equals(r[3])) {
            return null;
        }
        // Email giả do hệ thống đặt cho tài khoản chưa có email, không có hộp thư thật.
        if (email == null || email.isBlank() || !email.contains("@")
                || email.endsWith(PasswordResetService.PLACEHOLDER_DOMAIN)) {
            record(notificationId, null, "SKIPPED", "Tài khoản chưa có thư điện tử");
            return null;
        }
        if (!mail.configured()) {
            record(notificationId, email.trim(), "SKIPPED", "Chưa cấu hình máy chủ thư");
            return null;
        }
        return record(notificationId, email.trim(), "PENDING", null);
    }

    private Long record(long notificationId, String email, String status, String error) {
        List<Long> ids = jdbc.queryForList("""
                INSERT INTO notification_emails (notification_id, recipient_email, status, error)
                VALUES (?, ?, ?, ?) ON CONFLICT (notification_id) DO NOTHING RETURNING id""", Long.class,
                notificationId, email, status, error);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private void dispatch(long emailId) {
        if (executor == null) {
            deliver(emailId);
        } else {
            executor.execute(() -> deliver(emailId));
        }
    }

    /** Gửi một thư và ghi kết quả vào {@code notification_emails}. */
    void deliver(long emailId) {
        deliver(emailId, 0);
    }

    /** @param attempts số lần đã gửi lúc chọn thư này, khác với CSDL nghĩa là nơi khác đã nhận gửi */
    private void deliver(long emailId, int attempts) {
        int claimed = jdbc.update("""
                UPDATE notification_emails SET attempts = attempts + 1
                WHERE id = ? AND attempts = ? AND status IN ('PENDING', 'FAILED')""", emailId, attempts);
        if (claimed == 0) {
            return;
        }
        List<Mail> found = jdbc.query("""
                SELECT e.id, e.recipient_email, n.type, n.level, n.title, n.body, n.link, u.user_type
                FROM notification_emails e JOIN notifications n ON n.id = e.notification_id
                JOIN users u ON u.id = n.recipient_id WHERE e.id = ?""",
                (rs, i) -> new Mail(rs.getLong(1), rs.getString(2), parse(rs.getString(3)),
                        NotificationLevel.valueOf(rs.getString(4)), rs.getString(5), rs.getString(6), rs.getString(7),
                        UserType.valueOf(rs.getString(8))), emailId);
        if (found.isEmpty()) {
            return;
        }
        Mail m = found.getFirst();
        try {
            boolean sent = mail.deliver(m.email(), subject(m), content(m));
            jdbc.update("""
                    UPDATE notification_emails SET status = ?, error = ?,
                        sent_at = CASE WHEN ? THEN now() ELSE sent_at END WHERE id = ?""",
                    sent ? "SENT" : "SKIPPED", sent ? null : "Gửi thư đang tắt hoặc chưa cấu hình máy chủ thư", sent, emailId);
        } catch (RuntimeException e) {
            // Lấy lỗi gốc của máy chủ thư vì rõ hơn câu chung của MailService.
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            String error = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
            jdbc.update("UPDATE notification_emails SET status = 'FAILED', error = ? WHERE id = ?",
                    error.length() > 500 ? error.substring(0, 500) : error, emailId);
        }
    }

    /** Gửi lại thư lỗi và thư bị bỏ lại trong hàng đợi. Còn lỗi sau {@link #MAX_ATTEMPTS} lần thì báo quản trị viên mỗi ngày một lần. */
    @Scheduled(fixedDelayString = "${app.notifications.mail-retry-ms:300000}", initialDelay = 120_000)
    public void retry() {
        lock.runExclusive("notification-mail-retry", Duration.ofMinutes(10), Duration.ofMinutes(1), this::retryNow);
    }

    void retryNow() {
        jdbc.update("""
                UPDATE notification_emails SET status = 'FAILED', attempts = ?, error = 'Ứng dụng dừng khi chưa gửi xong thư'
                WHERE status = 'PENDING' AND created_at < now() - make_interval(secs => CASE WHEN attempts > 0 THEN ? ELSE ? END)""",
                MAX_ATTEMPTS, SEND_LIMIT.toSeconds(), PENDING_LIMIT.toSeconds());
        List<Due> due = jdbc.query("""
                SELECT id, attempts FROM notification_emails
                WHERE (status = 'FAILED' AND attempts < ? OR status = 'PENDING' AND attempts = 0)
                  AND created_at < now() - make_interval(secs => ?) ORDER BY id LIMIT 200""",
                (rs, i) -> new Due(rs.getLong(1), rs.getInt(2)), MAX_ATTEMPTS, RETRY_AFTER.toSeconds());
        for (Due mail : due) {
            deliver(mail.id(), mail.attempts());
        }
        Long gaveUp = jdbc.queryForObject("""
                SELECT count(*) FROM notification_emails WHERE status = 'FAILED' AND attempts >= ?
                  AND created_at > now() - interval '1 day'""", Long.class, MAX_ATTEMPTS);
        Long alerted = jdbc.queryForObject("""
                SELECT count(*) FROM notifications WHERE type = 'SYSTEM_ALERT' AND title = ?
                  AND created_at > now() - interval '1 day'""", Long.class, FAILURE_ALERT);
        if (gaveUp != null && gaveUp > 0 && alerted != null && alerted == 0) {
            String error = jdbc.queryForList("""
                    SELECT error FROM notification_emails WHERE status = 'FAILED' AND attempts >= ?
                    ORDER BY id DESC LIMIT 1""", String.class, MAX_ATTEMPTS).stream().findFirst().orElse("");
            for (Long admin : jdbc.queryForList("""
                    SELECT DISTINCT u.id FROM users u JOIN user_roles ur ON ur.user_id = u.id
                    JOIN roles r ON r.id = ur.role_id WHERE r.code = 'ADMIN' AND u.status = 'ACTIVE'""", Long.class)) {
                notifications.notify(NotificationType.SYSTEM_ALERT, admin, NotificationLevel.ERROR, FAILURE_ALERT,
                        "%d thư thông báo trong 24 giờ qua không gửi được. Lỗi gần nhất: %s".formatted(gaveUp, error),
                        "/notification-settings");
            }
        }
    }


    private static String subject(Mail m) {
        String title = m.title().replaceAll("[\r\n]+", " ");
        return title.length() > 200 ? title.substring(0, 199) + "…" : title;
    }

    /** Đường dẫn đầy đủ: địa chỉ giao diện, cổng của người nhận và đường dẫn trong thông báo. */
    String url(String link, UserType userType) {
        if (link == null || !link.startsWith("/") || link.startsWith("//")) {
            return frontendUrl;
        }
        String portal = Arrays.stream(Portal.values()).filter(p -> p.userType() == userType).findFirst()
                .map(p -> "/" + p.prefix()).orElse("");
        return frontendUrl + portal + link;
    }

    MailContent content(Mail m) {
        MailContent.Tone tone = switch (m.level()) {
            case ERROR -> MailContent.Tone.ERROR;
            case WARNING -> MailContent.Tone.WARNING;
            case SUCCESS -> MailContent.Tone.SUCCESS;
            default -> MailContent.Tone.INFO;
        };
        return MailContent.titled(m.title())
                .label(m.type().label())
                .paragraph(m.body())
                .action("Xem trên hệ thống", url(m.link(), m.userType()))
                .note("Không muốn nhận email loại này? Vào Hồ sơ cá nhân → Thông báo để tắt.")
                .tone(tone);
    }

    private static NotificationType parse(String type) {
        try {
            return NotificationType.valueOf(type);
        } catch (IllegalArgumentException | NullPointerException e) {
            return NotificationType.ADMIN_MESSAGE;
        }
    }
}
