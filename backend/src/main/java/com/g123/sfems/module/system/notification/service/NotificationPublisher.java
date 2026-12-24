package com.g123.sfems.module.system.notification.service;

import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.module.system.notification.api.dto.NotificationResponse;
import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.messaging.PostgresEventBus;
import com.g123.sfems.shared.security.Permissions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Đẩy thông báo mới tới các phiên WebSocket đang mở của người nhận. Đẩy lỗi thì không mất gì vì thông báo đã lưu trong CSDL,
 * chuông đọc lại qua API.
 *
 * <p>Spring chuyển {@code /user/queue/notifications} tới đúng phiên theo tên người dùng. Tên đó là id tài khoản dạng chuỗi, phải
 * khớp với tên {@code StompAuthChannelInterceptor} đặt.
 */
@Component
public class NotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationPublisher.class);

    /** Nơi client đăng ký nhận, chưa kể tiền tố {@code /user} do Spring thêm. */
    public static final String DESTINATION = "/queue/notifications";

    /** Nhãn của thông báo trên kênh sự kiện dùng chung. */
    static final String KIND = "notify";

    private final SimpMessagingTemplate messaging;
    private final NotificationService notifications;
    private final AuthorizationService authorizationService;
    private final PostgresEventBus bus;
    // Dùng TransactionTemplate vì deliver được gọi nội bộ trong bean, không qua proxy nên @Transactional không có tác dụng.
    private final TransactionTemplate readTx;

    public NotificationPublisher(SimpMessagingTemplate messaging,
                                 NotificationService notifications,
                                 AuthorizationService authorizationService,
                                 PostgresEventBus bus,
                                 PlatformTransactionManager transactionManager) {
        this.messaging = messaging;
        this.notifications = notifications;
        this.authorizationService = authorizationService;
        this.bus = bus;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /** Đẩy thông báo tạo ở node này rồi báo các node khác. Chờ commit xong mới đẩy, để không báo một dòng có thể bị rollback. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRaised(NotificationRaised raised) {
        deliver(raised.id(), raised.recipientId());
        bus.publish(KIND, "%d:%d".formatted(raised.id(), raised.recipientId()));
    }

    /**
     * Đẩy thông báo tạo ở node khác. Sự kiện chỉ mang hai id, node này tự đọc lại dòng, vì NOTIFY của PostgreSQL giới hạn 8000 byte.
     */
    @EventListener
    public void onRemote(PostgresEventBus.RemoteEvent remote) {
        if (!KIND.equals(remote.kind())) {
            return;
        }
        String[] parts = remote.payload().split(":");
        if (parts.length < 2) {
            log.warn("Ignoring unrecognised notification message: {}", remote.payload());
            return;
        }
        try {
            deliver(Long.parseLong(parts[0]), Long.parseLong(parts[1]));
        } catch (NumberFormatException e) {
            log.warn("Ignoring unrecognised notification message: {}", remote.payload());
        }
    }

    /** Gửi tới các phiên của người nhận đang mở ở node này. Không có phiên nào thì broker tự bỏ qua. */
    public void deliver(long notificationId, long recipientId) {
        // Kiểm lại quyền cho từng thông báo, vì kết nối có thể mở lâu hơn thời gian người dùng còn quyền.
        if (!authorizationService.has(recipientId, Permissions.NOTIFICATIONS_READ)) {
            log.debug("Not delivering {} — recipient {} may not read notifications", notificationId, recipientId);
            return;
        }

        try {
            // Đọc và dựng phản hồi trong cùng giao dịch vì có liên kết LAZY. Bắt lỗi không tìm thấy ở ngoài template để
            // giao dịch rollback đúng cách.
            NotificationResponse body = readTx.execute(status -> {
                Notification notification = notifications.get(recipientId, notificationId);
                return NotificationResponse.from(notification);
            });
            messaging.convertAndSendToUser(
                    String.valueOf(recipientId),
                    DESTINATION,
                    body);
        } catch (ResourceNotFoundException e) {
            // Thông báo đã bị xoá trước khi đẩy.
            log.debug("Notification {} no longer exists", notificationId);
        }
    }
}
