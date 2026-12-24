package com.g123.sfems.module.system.notification.service;

import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.system.notification.repo.NotificationRepository;
import com.g123.sfems.module.system.notification.repo.NotificationSpecifications;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.web.ListParams;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo thông báo và đọc thông báo của chính mình.
 *
 * <p>Mọi hàm đọc tự giới hạn theo id người nhận, không dựa vào bộ lọc trên URL. Thông báo của người khác trả 404 như không tồn
 * tại, để không lộ id nào có thật.
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    /** Các cột danh sách cho phép sắp xếp. */
    private static final Set<String> SORTABLE = Set.of("id", "level", "title", "createdAt", "readAt");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final NotificationRepository repository;

    // Tìm người nhận qua UserService để id không tồn tại trả 404 như API tài khoản.
    private final UserService userService;

    private final ApplicationEventPublisher events;

    private final NotificationSettingsService settings;

    public NotificationService(NotificationRepository repository,
                               UserService userService,
                               ApplicationEventPublisher events,
                               NotificationSettingsService settings) {
        this.repository = repository;
        this.userService = userService;
        this.events = events;
        this.settings = settings;
    }

    /**
     * Gửi thông báo loại {@code ADMIN_MESSAGE}.
     *
     * @param link đường dẫn màn hình cần mở, không kèm địa chỉ máy chủ, có thể null
     */
    @Transactional
    public Notification notify(Long recipientId, NotificationLevel level, String title, String body, String link) {
        return notify(NotificationType.ADMIN_MESSAGE, recipientId, level, title, body, link);
    }

    /**
     * Gửi thông báo theo loại. Loại bị quản trị viên tắt trên hệ thống thì không ghi gì và trả {@code null}. Email do
     * {@code NotificationMailer} gửi sau commit.
     */
    @Transactional
    public Notification notify(NotificationType type, Long recipientId, NotificationLevel level, String title,
                               String body, String link) {
        return notify(type, recipientId, level, title, body, link, true);
    }

    /**
     * {@code email = false} thì lần này chỉ báo trên hệ thống, không gửi thư dù cài đặt cho phép. Dùng cho lời nhắc lặp hằng ngày.
     */
    @Transactional
    public Notification notify(NotificationType type, Long recipientId, NotificationLevel level, String title,
                               String body, String link, boolean email) {
        if (!settings.setting(type).inAppEnabled()) {
            return null;
        }
        User recipient = userService.get(recipientId);
        Notification saved = repository.save(new Notification(type, recipient, level, clip(title.trim(), 255),
                clip(trimToNull(body), 2000), trimToNull(link)));

        events.publishEvent(new NotificationRaised(saved.getId(), recipient.getId(), email));
        return saved;
    }

    public Page<Notification> list(Long recipientId, ListParams params) {
        return repository.findAll(
                mine(recipientId).and(NotificationSpecifications.from(params)),
                params.pageable(SORTABLE, DEFAULT_SORT));
    }

    public List<Notification> getMany(Long recipientId, List<Long> ids) {
        return repository.findAll(
                mine(recipientId).and((root, query, cb) -> root.get("id").in(ids)));
    }

    /** Các thông báo mới nhất cho chuông. */
    public List<Notification> recent(Long recipientId) {
        return repository.findTop20ByRecipientIdOrderByCreatedAtDescIdDesc(recipientId);
    }

    public long unreadCount(Long recipientId) {
        return repository.countByRecipientIdAndReadAtIsNull(recipientId);
    }

    public Notification get(Long recipientId, Long id) {
        return repository.findOne(mine(recipientId).and((root, query, cb) -> cb.equal(root.get("id"), id)))
                .orElseThrow(() -> new ResourceNotFoundException("Notification", id));
    }

    @Transactional
    public Notification markRead(Long recipientId, Long id) {
        Notification notification = get(recipientId, id);
        notification.markRead(Instant.now());
        return repository.save(notification);
    }

    /** @return số thông báo vừa được đánh dấu */
    @Transactional
    public int markAllRead(Long recipientId) {
        return repository.markAllRead(recipientId, Instant.now());
    }

    @Transactional
    public Notification delete(Long recipientId, Long id) {
        Notification notification = get(recipientId, id);
        repository.delete(notification);
        // Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE.
        return notification;
    }

    /** Điều kiện "thông báo của tôi", luôn được ghép thêm nên bộ lọc trên URL không mở rộng được phạm vi. */
    private static Specification<Notification> mine(Long recipientId) {
        return (root, query, cb) -> cb.equal(root.get("recipient").get("id"), recipientId);
    }

    private static String clip(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
