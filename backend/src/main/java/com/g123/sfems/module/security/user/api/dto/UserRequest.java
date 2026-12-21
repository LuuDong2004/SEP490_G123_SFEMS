package com.g123.sfems.module.security.user.api.dto;

import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.shared.security.PasswordPolicy;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Body của {@code POST /users}. Bỏ trống mật khẩu thì hệ thống gửi thư mời, người dùng tự đặt mật khẩu qua link. */
public record UserRequest(
        @NotBlank(message = "Vui lòng nhập tên đăng nhập")
        @Size(min = 3, message = "Tên đăng nhập tối thiểu 3 ký tự")
        @Text(value = FieldRule.USERNAME, label = "Tên đăng nhập", max = 100)
        String username,

        @NotBlank(message = "Vui lòng nhập email")
        @Text(value = FieldRule.EMAIL, label = "Email")
        String email,

        @NotBlank(message = "Vui lòng nhập họ tên")
        @Text(value = FieldRule.PERSON_NAME, label = "Họ tên", min = 2)
        String fullName,

        // Chỉ kiểm độ dài ở đây, quy tắc mật khẩu đầy đủ ở PasswordPolicy.
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự")
        String password,

        /** Không gửi thì tài khoản mới ở trạng thái hoạt động. */
        UserStatus status,

        /** Trường công tác, chỉ điền cho tài khoản trường. */
        @Valid
        SchoolRef school,

        /** Cơ quan quản lý, chỉ điền cho tài khoản Sở. Tài khoản quản trị bỏ trống cả trường lẫn cơ quan. */
        @Valid
        ManagingBodyRef managingBody,

        @NotEmpty(message = "Vui lòng chọn ít nhất một vai trò")
        @Valid
        List<RoleRef> roles,

        /** Thông tin riêng theo loại tài khoản, không bắt buộc. */
        @Valid
        UserProfileRequest profile) {

    /** Mật khẩu bỏ khoảng trắng. */
    public UserRequest {
        password = PasswordPolicy.strip(password);
    }
}
