package com.g123.sfems.shared.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Người thao tác cho nhật ký hoạt động khi request chưa có phiên (đăng nhập, đăng xuất). Endpoint xác thực ghi vào
 * attribute của request, bộ ghi nhật ký đọc lại ở cuối request.
 */
public final class ActivityActor {

    /** Id tài khoản, khi đăng nhập thành công hoặc đăng xuất với token hợp lệ. */
    public static final String ID_ATTRIBUTE = "activity.actorId";
    /** Tên đăng nhập đã nhập, dùng cho lần đăng nhập sai. */
    public static final String NAME_ATTRIBUTE = "activity.actorName";

    private ActivityActor() {
    }

    public static void id(HttpServletRequest request, Long userId) {
        if (request != null && userId != null) {
            request.setAttribute(ID_ATTRIBUTE, userId);
        }
    }

    public static void name(HttpServletRequest request, String name) {
        if (request != null && name != null && !name.isBlank()) {
            request.setAttribute(NAME_ATTRIBUTE, name.trim());
        }
    }
}
