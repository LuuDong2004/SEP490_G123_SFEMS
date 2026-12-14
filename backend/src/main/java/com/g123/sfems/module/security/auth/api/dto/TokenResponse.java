package com.g123.sfems.module.security.auth.api.dto;

/**
 * Cặp token và tài khoản, trả về khi đăng nhập, làm mới token và đổi mật khẩu.
 *
 * @param accessToken  token gửi kèm mọi yêu cầu sau đó
 * @param refreshToken dùng để lấy cặp token kế tiếp, mỗi token chỉ dùng một lần nên client phải lưu token mới
 * @param tokenType    luôn là {@code Bearer}
 * @param expiresIn    số giây tới khi {@code accessToken} hết hạn, để client làm mới trước
 * @param user         tài khoản đang đăng nhập, quyền lấy riêng ở {@code GET /auth/permissions}
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        CurrentUserResponse user) {

    public static final String BEARER = "Bearer";

    public static TokenResponse of(String accessToken, String refreshToken,
                                   long expiresIn, CurrentUserResponse user) {
        return new TokenResponse(accessToken, refreshToken, BEARER, expiresIn, user);
    }
}
