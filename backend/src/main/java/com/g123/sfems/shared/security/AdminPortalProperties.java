package com.g123.sfems.shared.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình cổng Admin, đọc từ {@code app.portal.*}.
 *
 * @param adminMfaRequired      bắt buộc xác thực hai lớp với tài khoản SYSTEM, mặc định không. Bật bằng
 * {@code APP_PORTAL_ADMIN_MFA_REQUIRED=true}
 * @param adminAllowedIps       IP / dải CIDR được vào khu quản trị, rỗng là không giới hạn
 * @param adminSessionTtl       thời gian tối đa của một phiên SYSTEM tính từ lúc đăng nhập
 * @param adminAccessTokenTtl   hạn access token của tài khoản SYSTEM
 */
@ConfigurationProperties(prefix = "app.portal")
public record AdminPortalProperties(
        Boolean adminMfaRequired,
        List<String> adminAllowedIps,
        Duration adminSessionTtl,
        Duration adminAccessTokenTtl) {

    public AdminPortalProperties {
        adminMfaRequired = adminMfaRequired != null && adminMfaRequired;
        adminAllowedIps = adminAllowedIps == null ? List.of()
                : adminAllowedIps.stream().map(String::trim).filter(ip -> !ip.isEmpty()).toList();
        adminSessionTtl = adminSessionTtl == null ? Duration.ofHours(8) : adminSessionTtl;
        adminAccessTokenTtl = adminAccessTokenTtl == null ? Duration.ofMinutes(5) : adminAccessTokenTtl;
    }
}
