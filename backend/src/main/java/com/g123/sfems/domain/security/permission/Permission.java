package com.g123.sfems.domain.security.permission;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;

/**
 * Một mã quyền. {@link #getCode()} là chuỗi {@code @PreAuthorize} so và frontend hỏi.
 * Danh mục quyền do Liquibase nạp, API chỉ cho đọc.
 */
@Entity
@Table(name = "permissions")
public class Permission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Dạng {@code resource:action}, ví dụ {@code users:write}. */
    @Column(nullable = false, length = 128, unique = true)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 500)
    private String description;

    /** Quyền có sẵn của hệ thống, nạp bằng migration cùng endpoint kiểm nó. */
    @Column(name = "system_permission", nullable = false)
    private boolean systemPermission;

    /** Phạm vi quyền, quyết định loại vai được mang quyền này. */
    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 16)
    private PermissionScope scope = PermissionScope.ORGANIZATION;

    protected Permission() {
        // for JPA
    }

    public Permission(String code, String name, String description, boolean systemPermission) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.systemPermission = systemPermission;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isSystemPermission() {
        return systemPermission;
    }

    public PermissionScope getScope() {
        return scope;
    }

    /** So bằng khoá chính, bản chưa lưu chỉ bằng chính nó. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Permission permission)) {
            return false;
        }
        return id != null && id.equals(permission.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
