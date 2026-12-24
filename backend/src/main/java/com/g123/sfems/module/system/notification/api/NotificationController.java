package com.g123.sfems.module.system.notification.api;

import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.module.system.notification.api.dto.NotificationRequest;
import com.g123.sfems.module.system.notification.api.dto.NotificationResponse;
import com.g123.sfems.module.system.notification.api.dto.UnreadCountResponse;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.Permissions;
import com.g123.sfems.shared.web.ListParams;
import com.g123.sfems.shared.web.ListResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API thông báo của chính người gọi {@code /api/notifications}. Người nhận luôn lấy từ token, không có tham số nào để đọc thông
 * báo của người khác.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    /** Danh sách có lọc và phân trang, hoặc lấy theo nhiều {@code id}. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public ResponseEntity<List<NotificationResponse>> list(@RequestParam MultiValueMap<String, String> query) {
        long me = currentUserId();
        ListParams params = new ListParams(query);

        List<Long> ids = params.ids();
        if (!ids.isEmpty()) {
            List<NotificationResponse> rows = service.getMany(me, ids).stream()
                    .map(NotificationResponse::from)
                    .toList();
            return ListResponse.of(rows, rows.size());
        }

        Page<Notification> page = service.list(me, params);
        return ListResponse.of(page.map(NotificationResponse::from).getContent(), page.getTotalElements());
    }

    /** Các thông báo mới nhất cho danh sách thả xuống của chuông. */
    @GetMapping("/recent")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public List<NotificationResponse> recent() {
        return service.recent(currentUserId()).stream()
                .map(NotificationResponse::from)
                .toList();
    }

    /** Số thông báo chưa đọc. */
    @GetMapping("/unread-count")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(service.unreadCount(currentUserId()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public NotificationResponse get(@PathVariable Long id) {
        return NotificationResponse.from(service.get(currentUserId(), id));
    }

    /** Gửi thông báo cho người khác. Cần quyền {@code users:write} vì đây là API duy nhất tác động tới tài khoản khác. */
    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.USERS_WRITE + "')")
    public ResponseEntity<NotificationResponse> create(@Valid @RequestBody NotificationRequest request) {
        Notification created = service.notify(
                request.recipientId(), request.level(), request.title(), request.body(), request.link());
        return ResponseEntity
                .created(URI.create("/api/notifications/" + created.getId()))
                .body(NotificationResponse.from(created));
    }

    /** Đánh dấu một thông báo đã đọc. Là API riêng vì người nhận không được sửa gì khác trên thông báo. */
    @PostMapping("/{id}/read")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public NotificationResponse markRead(@PathVariable Long id) {
        return NotificationResponse.from(service.markRead(currentUserId(), id));
    }

    /** Đánh dấu tất cả đã đọc. */
    @PostMapping("/read-all")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_READ + "')")
    public Map<String, Object> markAllRead() {
        return Map.of("marked", service.markAllRead(currentUserId()));
    }

    /** Trả lại dòng vừa xoá vì giao diện đọc nội dung phản hồi của lệnh DELETE. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.NOTIFICATIONS_DELETE + "')")
    public NotificationResponse delete(@PathVariable Long id) {
        return NotificationResponse.from(service.delete(currentUserId(), id));
    }

    /** Tài khoản của người gọi, lấy từ token đã xác thực, không lấy từ tham số. */
    private static long currentUserId() {
        return CurrentUser.id().orElseThrow(() -> new BadCredentialsException("Chưa đăng nhập"));
    }
}
