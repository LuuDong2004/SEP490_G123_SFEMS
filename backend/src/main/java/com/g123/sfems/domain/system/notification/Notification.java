package com.g123.sfems.domain.system.notification;

import com.g123.sfems.domain.security.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Một thông báo gửi cho đúng một tài khoản. Gửi cho nhiều người là nhiều dòng, vì trạng thái đã đọc là của từng người.
 * WebSocket chỉ để báo ngay, ai không trực tuyến thì đọc lại ở đây khi đăng nhập.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LAZY: mọi truy vấn đã lọc theo một người nhận, không cần nạp lại tài khoản đó.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationLevel level = NotificationLevel.INFO;

    /** Thông báo về việc gì, quyết định có gửi email không. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type = NotificationType.ADMIN_MESSAGE;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(length = 2000)
    private String body;

    /** Đường dẫn trên frontend để mở, null khi không có gì để mở. */
    @Column(length = 500)
    private String link;

    /** Lúc đọc, null là chưa đọc. */
    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Notification() {
        // for JPA
    }

    public Notification(User recipient, NotificationLevel level, String title, String body, String link) {
        this(NotificationType.ADMIN_MESSAGE, recipient, level, title, body, link);
    }

    public Notification(NotificationType type, User recipient, NotificationLevel level, String title, String body,
                        String link) {
        this.type = type == null ? NotificationType.ADMIN_MESSAGE : type;
        this.recipient = recipient;
        this.level = level == null ? NotificationLevel.INFO : level;
        this.title = title;
        this.body = body;
        this.link = link;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean isRead() {
        return readAt != null;
    }

    /** Đánh dấu đã đọc. Gọi lại không đổi thời điểm đọc lần đầu. */
    public void markRead(Instant when) {
        if (readAt == null) {
            readAt = when;
        }
    }

    public Long getId() {
        return id;
    }

    public User getRecipient() {
        return recipient;
    }

    public NotificationType getType() {
        return type;
    }

    public NotificationLevel getLevel() {
        return level;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getLink() {
        return link;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Notification notification)) {
            return false;
        }
        return id != null && id.equals(notification.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
