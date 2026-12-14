package com.g123.sfems.shared.security;

import org.springframework.security.access.AccessDeniedException;

/**
 * Khu quản trị từ chối: IP không được phép hoặc tài khoản SYSTEM chưa bật xác thực hai lớp. Trả 403 kèm
 * {@code adminBlock} để frontend biết lý do.
 */
public class AdminAccessDeniedException extends AccessDeniedException {

    public enum Reason { IP, MFA }

    public static final String IP_MESSAGE = "Máy này không được phép vào khu quản trị";
    public static final String MFA_MESSAGE = "Tài khoản quản trị phải bật xác thực qua email trước khi dùng hệ thống";

    private final Reason reason;

    private AdminAccessDeniedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public static AdminAccessDeniedException ip() {
        return new AdminAccessDeniedException(Reason.IP, IP_MESSAGE);
    }

    public static AdminAccessDeniedException mfa() {
        return new AdminAccessDeniedException(Reason.MFA, MFA_MESSAGE);
    }

    public Reason getReason() {
        return reason;
    }
}
