package com.g123.sfems.domain.security.permission;

import com.g123.sfems.domain.security.user.UserType;

/** Phạm vi của một quyền, lưu ở {@code permissions.scope}. Database chặn gán quyền sai loại vai. */
public enum PermissionScope {
    /** Chỉ quản trị hệ thống: tài khoản, vai, phạm vi dòng, nhật ký… */
    SYSTEM("Quản trị hệ thống"),
    /**
     * Nghiệp vụ của Sở và trường. Quản trị viên mang được quyền nào trong nhóm này do {@code PermissionGrants} quyết định.
     */
    ORGANIZATION("Nghiệp vụ đơn vị"),
    /** Mọi loại tài khoản. */
    COMMON("Dùng chung");

    private final String label;

    PermissionScope(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Vai loại {@code roleType} có được mang quyền thuộc phạm vi này không. */
    public boolean fits(UserType roleType) {
        return switch (this) {
            case COMMON -> true;
            case SYSTEM -> roleType == UserType.SYSTEM;
            // Quản trị viên xem được nghiệp vụ để hỗ trợ, PermissionGrants lọc tiếp từng quyền.
            case ORGANIZATION -> true;
        };
    }
}
