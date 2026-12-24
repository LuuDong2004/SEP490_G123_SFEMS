package com.g123.sfems.domain.system.notification;

/** Mức độ của thông báo, frontend dùng để chọn biểu tượng và màu. Việc gì thì xem {@link NotificationType}. */
public enum NotificationLevel {

    /** Tin thường, mặc định. */
    INFO,

    /** Việc đã xong và thành công. */
    SUCCESS,

    /** Cần chú ý trước khi thành sự cố. */
    WARNING,

    /** Có lỗi. */
    ERROR
}
