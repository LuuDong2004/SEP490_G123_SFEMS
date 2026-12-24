package com.g123.sfems.shared.security;

import com.g123.sfems.domain.security.user.UserType;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Người đang gọi request hiện tại, đọc từ access token đã kiểm. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** Id người đang đăng nhập, rỗng khi chưa đăng nhập. */
    public static Optional<Long> id() {
        return jwt().map(Jwt::getSubject).map(subject -> {
            try {
                return Long.valueOf(subject);
            } catch (NumberFormatException e) {
                // Token do hệ thống cấp luôn có subject là id người dùng.
                return null;
            }
        });
    }

    /** Phiên đăng nhập của request (claim {@code sid}), rỗng với token cũ hoặc token của khoá API. */
    public static Optional<String> sessionId() {
        return jwt().map(token -> token.getClaimAsString(JwtService.CLAIM_SESSION));
    }

    public static Optional<String> username() {
        return jwt().map(token -> token.getClaimAsString(JwtService.CLAIM_USERNAME));
    }

    /** Loại tài khoản (claim {@code userType}), rỗng với token cũ. */
    public static Optional<UserType> userType() {
        return jwt().map(token -> token.getClaimAsString(JwtService.CLAIM_USER_TYPE)).map(value -> {
            try {
                return UserType.valueOf(value);
            } catch (IllegalArgumentException e) {
                return null;
            }
        });
    }

    /** Request có mã quyền này không. */
    public static boolean has(String permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(granted -> permission.equals(granted.getAuthority()));
    }

    private static Optional<Jwt> jwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt token)) {
            return Optional.empty();
        }
        return Optional.of(token);
    }
}
