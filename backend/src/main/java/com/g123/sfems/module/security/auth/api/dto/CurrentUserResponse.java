package com.g123.sfems.module.security.auth.api.dto;

import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import java.time.Instant;

/** Thông tin tài khoản đang đăng nhập. Vai và quyền nằm ở {@link AuthoritiesResponse}. */
public record CurrentUserResponse(
        Long id,
        String username,
        String email,
        String fullName,
        /** Loại tài khoản, quyết định khung giao diện được vào. */
        UserType userType,
        /** Đã bật xác thực qua email chưa. */
        boolean secondFactor,
        /** Lần đổi mật khẩu gần nhất, để giao diện nhắc đổi khi quá lâu. */
        Instant passwordChangedAt,
        /**
         * Tài khoản quản trị chưa bật xác thực qua email trong khi cổng quản trị bắt buộc. Khi đó mọi API ngoài
         * {@code /api/auth/**} trả 403, giao diện đưa thẳng tới bước bật.
         */
        boolean mfaSetupRequired) {

    /** @param adminPortal luật cổng quản trị, để biết tài khoản còn phải bật xác thực qua email không */
    public static CurrentUserResponse from(User user, AdminPortalPolicy adminPortal) {
        boolean secondFactor = user.isMfaEmail();
        return new CurrentUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getUserType(),
                secondFactor,
                user.getPasswordChangedAt(),
                adminPortal.secondFactorMissing(user.getUserType(), secondFactor));
    }
}
