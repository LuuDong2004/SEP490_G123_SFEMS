package com.g123.sfems.module.security.role.api.dto;

import com.g123.sfems.domain.security.permission.PermissionScope;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.domain.security.role.Role;
import java.util.Comparator;
import java.util.List;

/** Vai trò trả về giao diện, kèm danh sách quyền đầy đủ cho màn xem và form. */
public record RoleResponse(
        Long id,
        String code,
        String name,
        String description,
        boolean systemRole,
        UserType roleType,
        List<PermissionSummary> permissions) {

    /** Quyền rút gọn trong vai. */
    public record PermissionSummary(Long id, String code, String name, PermissionScope scope) {

        static PermissionSummary from(Permission permission) {
            return new PermissionSummary(permission.getId(), permission.getCode(), permission.getName(),
                    permission.getScope());
        }
    }

    public static RoleResponse from(Role role) {
        return new RoleResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.isSystemRole(),
                role.getRoleType(),
                role.getPermissions().stream()
                        // Sắp theo mã để thứ tự quyền không đổi giữa các lần tải.
                        .sorted(Comparator.comparing(Permission::getCode))
                        .map(PermissionSummary::from)
                        .toList());
    }
}
