package com.g123.sfems.module.security.user.api.dto;

import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body của {@code PATCH /users/{id}}. Ô null là giữ nguyên.
 * Không có ô mật khẩu, đặt mật khẩu dùng {@code POST /users/{id}/password}.
 */
public record UserPatchRequest(
        @Size(min = 3, message = "Tên đăng nhập tối thiểu 3 ký tự")
        @Text(value = FieldRule.USERNAME, label = "Tên đăng nhập", max = 100)
        String username,

        // Không cho xoá email vì tài khoản nào cũng cần email (thư mời, mã đăng nhập).
        @Size(min = 1, message = "Vui lòng nhập email")
        @Text(value = FieldRule.EMAIL, label = "Email")
        String email,

        @Size(min = 1, message = "Vui lòng nhập họ tên")
        @Text(value = FieldRule.PERSON_NAME, label = "Họ tên", min = 2)
        String fullName,

        UserStatus status,

        /** Trường công tác, xem {@link SchoolRef}. */
        @Valid
        SchoolRef school,

        /** Cơ quan quản lý, xem {@link ManagingBodyRef}. */
        @Valid
        ManagingBodyRef managingBody,

        // Không gửi: giữ vai cũ. Gửi danh sách rỗng: báo lỗi, tài khoản phải có ít nhất một vai.
        @Size(min = 1, message = "Vui lòng chọn ít nhất một vai trò")
        @Valid
        List<RoleRef> roles,

        /** Thông tin riêng theo loại tài khoản, không bắt buộc. */
        @Valid
        UserProfileRequest profile) {
}
