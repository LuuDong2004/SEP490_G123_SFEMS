package com.g123.sfems.module.system.notification.service;

/**
 * Sự kiện "đã ghi một thông báo". Các kênh gửi (WebSocket, email) lắng nghe sau commit, nơi tạo thông báo không cần biết kênh
 * nào.
 *
 * @param id    id thông báo, để nơi nghe tự đọc lại
 * @param email có xét gửi email lần này không
 */
public record NotificationRaised(long id, long recipientId, boolean email) {

    public NotificationRaised(long id, long recipientId) {
        this(id, recipientId, true);
    }
}
