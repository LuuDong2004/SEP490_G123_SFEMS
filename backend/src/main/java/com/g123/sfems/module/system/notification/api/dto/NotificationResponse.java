package com.g123.sfems.module.system.notification.api.dto;

import com.g123.sfems.domain.system.notification.Notification;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import java.time.Instant;

/**
 * Một thông báo, dùng chung cho API danh sách và kênh WebSocket. Không có người nhận vì mọi API đều chỉ trả thông báo của chính
 * người gọi.
 *
 * @param read suy từ {@code readAt} cho tiện giao diện
 * @param link đường dẫn màn hình cần mở, có thể null
 */
public record NotificationResponse(
        Long id,
        NotificationType type,
        NotificationLevel level,
        String title,
        String body,
        String link,
        boolean read,
        Instant readAt,
        Instant createdAt) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getLevel(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLink(),
                notification.isRead(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }
}
