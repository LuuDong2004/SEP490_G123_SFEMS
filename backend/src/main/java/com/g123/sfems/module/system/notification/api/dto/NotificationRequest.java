package com.g123.sfems.module.system.notification.api.dto;

import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Gửi thông báo cho một người qua API. Các phân hệ không dùng lớp này mà gọi thẳng {@code NotificationService.notify}.
 *
 * @param level để trống là {@code INFO}
 */
public record NotificationRequest(
        @NotNull(message = "Vui lòng chọn người nhận")
        Long recipientId,

        NotificationLevel level,

        @NotBlank(message = "Vui lòng nhập tiêu đề")
        @Text(value = FieldRule.SHORT_TEXT, label = "Tiêu đề")
        String title,

        @Text(value = FieldRule.LONG_TEXT, label = "Nội dung", max = 2000)
        String body,

        // Chỉ nhận đường dẫn trong hệ thống, để thông báo không dẫn người nhận ra trang lừa đảo bên ngoài.
        @Size(max = 500, message = "Liên kết tối đa 500 ký tự")
        @Pattern(regexp = "^$|^/[^/].*", message = "Liên kết phải là đường dẫn trong hệ thống (bắt đầu bằng /)")
        String link) {
}
