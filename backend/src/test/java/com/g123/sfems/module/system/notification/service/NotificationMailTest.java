package com.g123.sfems.module.system.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.module.system.notification.service.NotificationSettingsService.PreferenceChange;
import com.g123.sfems.module.system.notification.service.NotificationSettingsService.TypeSettingChange;
import com.g123.sfems.shared.exception.FieldValidationException;
import jakarta.mail.BodyPart;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import com.g123.sfems.shared.mail.FakeMailSenderConfig;
import com.g123.sfems.shared.mail.FakeMailSenderConfig.FakeMailSender;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kênh email của thông báo: ai nhận thư, ai không, thư lỗi được thử lại rồi báo quản trị. Máy chủ thư là bản giả, gửi
 * đồng bộ ({@code app.notifications.mail-async=false}).
 */
@SpringBootTest(properties = FakeMailSenderConfig.PROPERTIES)
@Import(FakeMailSenderConfig.class)
@Transactional
class NotificationMailTest {

    @Autowired
    NotificationService notifications;

    @Autowired
    NotificationSettingsService settings;

    @Autowired
    NotificationMailer mailer;

    @Autowired
    JavaMailSender sender;

    @Autowired
    JdbcTemplate jdbc;

    FakeMailSender fake;
    Long schoolUser;

    @BeforeEach
    void setUp() {
        fake = (FakeMailSender) sender;
        fake.sent.clear();
        fake.failing = false;
        // Thư kẹt sẵn trong CSDL không được lẫn vào số thư test đếm. Hoàn lại khi test kết thúc.
        jdbc.update("DELETE FROM notification_emails WHERE status IN ('PENDING', 'FAILED')");
        // Tài khoản trường riêng của test, có email thật để thư được gửi.
        Long school = jdbc.queryForObject("""
                INSERT INTO schools (code, name, status, created_at) VALUES ('TEST-MAIL', 'Trường thử thư', 'ACTIVE', now())
                RETURNING id""", Long.class);
        schoolUser = jdbc.queryForObject("""
                INSERT INTO users (username, email, password_hash, full_name, status, created_at, user_type)
                VALUES ('test.mail', 'test.mail@example.com', 'x', 'Cán bộ thử thư', 'ACTIVE', now(), 'SCHOOL')
                RETURNING id""", Long.class);
        jdbc.update("INSERT INTO user_schools (id, school_id) VALUES (?, ?)", schoolUser, school);
        // Đặt lại cấu hình mặc định của các loại thông báo.
        settings.updateTypeSettings(List.of(
                new TypeSettingChange(NotificationType.VOUCHER_RESULT, true, true),
                new TypeSettingChange(NotificationType.INVENTORY_CAMPAIGN, true, false)), null);
        jdbc.update("DELETE FROM notification_preferences WHERE user_id = ?", schoolUser);
    }

    @Test
    void emailGoesOutWhenTypeAndUserBothWantIt() throws MessagingException, IOException {
        Notification n = raise(NotificationType.VOUCHER_RESULT, "/purchase-proposals/show/7");
        afterCommit(n);

        assertThat(status(n)).isEqualTo("SENT");
        assertThat(fake.sent).hasSize(1);
        MimeMessage message = fake.sent.getFirst();
        assertThat(message.getSubject()).isEqualTo("[SFEMS] Đề xuất ĐX-0007 bị trả lại, cần sửa");
        assertThat(contentOf(message)).contains("/school/purchase-proposals/show/7");
    }

    @Test
    void noEmailWhenUserTurnedItOff() {
        settings.updatePreferences(schoolUser, UserType.SCHOOL,
                List.of(new PreferenceChange(NotificationType.VOUCHER_RESULT, false)));
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        afterCommit(n);

        assertThat(status(n)).isNull();
        assertThat(fake.sent).isEmpty();
    }

    @Test
    void noEmailWhenTypeHasEmailOff() {
        Notification n = raise(NotificationType.INVENTORY_CAMPAIGN, null);
        afterCommit(n);

        assertThat(status(n)).isNull();
        assertThat(fake.sent).isEmpty();
    }

    @Test
    void noEmailToPlaceholderAddress() {
        jdbc.update("UPDATE users SET email = 'test.mail@qltb.local' WHERE id = ?", schoolUser);
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        afterCommit(n);

        assertThat(status(n)).isEqualTo("SKIPPED");
        assertThat(fake.sent).isEmpty();
    }

    @Test
    void typeTurnedOffInAppRaisesNothing() {
        settings.updateTypeSettings(List.of(new TypeSettingChange(NotificationType.YEAR_PROFILE, false, true)), null);
        assertThat(settings.setting(NotificationType.YEAR_PROFILE).emailEnabled()).isFalse();
        assertThat(notifications.notify(NotificationType.YEAR_PROFILE, schoolUser, NotificationLevel.INFO, "Thử", null,
                null)).isNull();
    }

    @Test
    void systemAlertsCannotBeSilenced() {
        assertThatThrownBy(() -> settings.updateTypeSettings(
                List.of(new TypeSettingChange(NotificationType.SYSTEM_ALERT, false, false)), null))
                .isInstanceOf(FieldValidationException.class);
    }

    @Test
    void userOnlySeesAndSetsTypesMeantForThem() {
        assertThat(settings.preferences(schoolUser, UserType.SCHOOL))
                .extracting(NotificationSettingsService.Preference::type)
                .contains(NotificationType.VOUCHER_RESULT).doesNotContain(NotificationType.SYSTEM_ALERT);
        assertThatThrownBy(() -> settings.updatePreferences(schoolUser, UserType.SCHOOL,
                List.of(new PreferenceChange(NotificationType.SYSTEM_ALERT, false))))
                .isInstanceOf(FieldValidationException.class);
    }

    @Test
    void failedMailIsRetriedThenAdminsAreTold() {
        fake.failing = true;
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        afterCommit(n);
        assertThat(status(n)).isEqualTo("FAILED");

        jdbc.update("UPDATE notification_emails SET created_at = now() - interval '10 minutes' WHERE notification_id = ?",
                n.getId());
        jdbc.update("DELETE FROM notifications WHERE type = 'SYSTEM_ALERT' AND title = ?", NotificationMailer.FAILURE_ALERT);
        mailer.retryNow();

        assertThat(jdbc.queryForObject("SELECT attempts FROM notification_emails WHERE notification_id = ?",
                Integer.class, n.getId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'SYSTEM_ALERT' AND title = ?",
                Long.class, NotificationMailer.FAILURE_ALERT)).isPositive();
    }

    /** Ứng dụng dừng khi thư còn trong hàng đợi: dòng PENDING phải được lượt thử lại gửi, và chỉ gửi một lần. */
    @Test
    void queuedMailLostByRestartIsSentOnce() {
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        Long email = mailer.decide(n.getId());
        mailer.retryNow();
        assertThat(status(n)).isEqualTo("PENDING");

        age(n, "10 minutes");
        mailer.retryNow();
        assertThat(status(n)).isEqualTo("SENT");
        int sent = fake.sent.size();

        // Hàng đợi của node cũ tới lượt sau khi thư đã được gửi.
        mailer.deliver(email);
        mailer.retryNow();
        assertThat(fake.sent).hasSize(sent);
    }

    /** Thư đã có node nhận gửi thì lượt thử lại không gửi lần nữa. Quá lâu không có kết quả thì ghi là lỗi. */
    @Test
    void mailBeingSentElsewhereIsNotSentAgain() {
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        mailer.decide(n.getId());
        jdbc.update("UPDATE notification_emails SET attempts = 1 WHERE notification_id = ?", n.getId());
        age(n, "10 minutes");
        mailer.retryNow();
        assertThat(status(n)).isEqualTo("PENDING");

        age(n, "2 hours");
        mailer.retryNow();
        assertThat(status(n)).isEqualTo("FAILED");
        assertThat(fake.sent).isEmpty();
    }

    /** Thư kẹt từ lâu thì thôi không gửi, người nhận đã xem thông báo trên hệ thống. */
    @Test
    void pendingMailOlderThanADayIsGivenUp() {
        Notification n = raise(NotificationType.VOUCHER_RESULT, null);
        mailer.decide(n.getId());
        age(n, "2 days");
        mailer.retryNow();
        assertThat(status(n)).isEqualTo("FAILED");
        assertThat(fake.sent).isEmpty();
    }

    private void age(Notification n, String interval) {
        jdbc.update("UPDATE notification_emails SET created_at = now() - CAST(? AS interval) WHERE notification_id = ?",
                interval, n.getId());
    }

    private Notification raise(NotificationType type, String link) {
        return notifications.notify(type, schoolUser, NotificationLevel.WARNING, "Đề xuất ĐX-0007 bị trả lại, cần sửa",
                "Lý do: thiếu báo giá.", link);
    }

    private String status(Notification n) {
        return jdbc.queryForList("SELECT status FROM notification_emails WHERE notification_id = ?", String.class,
                n.getId()).stream().findFirst().orElse(null);
    }

    /** Chạy phần việc sau commit: quyết định có gửi thư không rồi gửi. */
    private void afterCommit(Notification n) {
        Long email = mailer.decide(n.getId());
        if (email != null) {
            mailer.deliver(email);
        }
    }

    /** Phần chữ thuần của thư. */
    private static String contentOf(Part part) throws MessagingException, IOException {
        Object content = part.getContent();
        if (content instanceof String text) {
            return part.isMimeType("text/html") ? "" : text;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart child = multipart.getBodyPart(i);
                out.append(contentOf(child));
            }
            return out.toString();
        }
        return "";
    }
}
