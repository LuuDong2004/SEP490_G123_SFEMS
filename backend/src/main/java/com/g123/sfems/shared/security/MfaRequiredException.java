package com.g123.sfems.shared.security;

import org.springframework.security.authentication.BadCredentialsException;

/**
 * Mật khẩu đúng nhưng tài khoản bật xác thực qua email và chưa gửi mã. Trả 401 kèm {@code mfaRequired} để màn đăng nhập
 * hiện ô nhập mã.
 */
public class MfaRequiredException extends BadCredentialsException {

    /**
     * Attribute đánh dấu request chỉ đang được hỏi mã, để {@code LoginRateLimitFilter} không tính là lần đăng nhập sai.
     */
    public static final String PROMPTED = MfaRequiredException.class.getName() + ".prompted";

    public MfaRequiredException(String message) {
        super(message);
    }
}
