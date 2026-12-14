package com.g123.sfems.shared.security;

import com.g123.sfems.domain.security.user.SystemUser;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserType;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

/**
 * Quy định của cổng Admin: IP được phép, bắt buộc xác thực hai lớp, phiên ngắn. Dùng chung cho {@code AuthService},
 * {@code AdminPortalGuard}, {@link JwtService} và {@code RefreshTokenService}.
 * IP lấy từ {@code getRemoteAddr()}, Tomcat đã thay bằng IP thật do proxy tin cậy gửi. Không đọc
 * {@code X-Forwarded-For} ở đây vì client giả mạo được.
 */
@Component
public class AdminPortalPolicy {

    private final AdminPortalProperties properties;
    private final List<IpAddressMatcher> allowed;

    public AdminPortalPolicy(AdminPortalProperties properties) {
        this.properties = properties;
        // Danh sách IP sai cú pháp thì không cho khởi động, tránh mở cổng Admin cho mọi IP.
        this.allowed = properties.adminAllowedIps().stream().map(IpAddressMatcher::new).toList();
    }

    /** IP này có được vào khu quản trị không. Danh sách rỗng là không giới hạn. */
    public boolean ipAllowed(String ip) {
        if (allowed.isEmpty()) {
            return true;
        }
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            return allowed.stream().anyMatch(matcher -> matcher.matches(ip));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * IP này có được dùng tài khoản {@code user} không: qua danh sách chung và danh sách riêng của tài khoản quản trị
     * ({@code user_systems.allowed_ips}) nếu có.
     */
    public boolean ipAllowed(User user, String ip) {
        if (!ipAllowed(ip)) {
            return false;
        }
        return !(user instanceof SystemUser admin) || AdminIps.matches(admin.allowedIpList(), ip);
    }

    /** Có bắt buộc xác thực hai lớp cho tài khoản SYSTEM không ({@code app.portal.admin-mfa-required}). */
    public boolean mfaRequired() {
        return properties.adminMfaRequired();
    }

    /** Tài khoản phải bật xác thực hai lớp trước khi dùng các chức năng khác. */
    public boolean secondFactorMissing(UserType type, boolean secondFactor) {
        return type == UserType.SYSTEM && properties.adminMfaRequired() && !secondFactor;
    }

    /** Hạn access token, tài khoản SYSTEM dùng hạn riêng nếu ngắn hơn hạn chung. */
    public Duration accessTokenTtl(UserType type, Duration standard) {
        if (type != UserType.SYSTEM) {
            return standard;
        }
        Duration admin = properties.adminAccessTokenTtl();
        return admin.compareTo(standard) < 0 ? admin : standard;
    }

    /**
     * Hạn refresh token cấp lúc {@code now}. Tài khoản SYSTEM không quá {@code sessionStartedAt + admin-session-ttl}, hết
     * mốc này phải đăng nhập lại dù có làm mới token.
     */
    public Instant refreshExpiry(UserType type, Instant now, Instant sessionStartedAt, Duration standard) {
        Instant normal = now.plus(standard);
        if (type != UserType.SYSTEM) {
            return normal;
        }
        Instant start = sessionStartedAt == null ? now : sessionStartedAt;
        Instant cap = start.plus(properties.adminSessionTtl());
        return cap.isBefore(normal) ? cap : normal;
    }
}
