package com.g123.sfems.module.security.permission.api.dto;

import com.g123.sfems.domain.security.permission.PermissionScope;
import com.g123.sfems.domain.security.permission.Permission;

/** Mã quyền trả về giao diện. */
public record PermissionResponse(
        Long id, String code, String name, String description, boolean systemPermission, PermissionScope scope) {

    public static PermissionResponse from(Permission permission) {
        return new PermissionResponse(
                permission.getId(),
                permission.getCode(),
                permission.getName(),
                permission.getDescription(),
                permission.isSystemPermission(),
                permission.getScope());
    }
}
