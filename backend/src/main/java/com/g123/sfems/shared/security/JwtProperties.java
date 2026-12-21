package com.g123.sfems.shared.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình token, đọc từ {@code app.security.jwt.*}.
 *
 * @param secret          khoá ký HS256, tối thiểu 32 byte, ngắn hơn thì ứng dụng không khởi động. Đặt bằng
 * {@code APP_SECURITY_JWT_SECRET}
 * @param issuer          claim {@code iss}, token có giá trị khác bị từ chối
 * @param accessTokenTtl  hạn access token, nên để ngắn vì không thu hồi được trước hạn
 * @param refreshTokenTtl hạn refresh token, tức thời gian giữ phiên mà không phải đăng nhập lại
 */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl) {

    /** Độ dài khoá tối thiểu của HS256, tính bằng byte. */
    public static final int MIN_SECRET_LENGTH = 32;

    /** Giá trị mặc định trong {@code application.properties}, chỉ dùng trên máy dev. */
    public static final String DEV_SECRET = "dev-only-secret-change-me-in-every-real-deployment";
}
