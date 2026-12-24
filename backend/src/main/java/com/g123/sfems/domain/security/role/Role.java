package com.g123.sfems.domain.security.role;

import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.domain.security.user.UserType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** Vai: một nhóm {@link Permission} có tên. API chỉ kiểm mã quyền, không kiểm tên vai. */
@Entity
@Table(name = "roles")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Mã vai, ví dụ {@code ADMIN}. Dữ liệu khởi tạo tham chiếu tới mã này. */
    @Column(nullable = false, length = 64, unique = true)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 500)
    private String description;

    /** Vai có sẵn của hệ thống: không xoá, không đổi mã được, quyền thì vẫn sửa được. */
    @Column(name = "system_role", nullable = false)
    private boolean systemRole;

    /** Loại tài khoản dùng vai này, cố định từ lúc tạo. Database chặn gán vai cho tài khoản khác loại. */
    @Enumerated(EnumType.STRING)
    @Column(name = "role_type", nullable = false, length = 16, updatable = false)
    private UserType roleType;

    // EAGER: đăng nhập cần mọi quyền của vai, danh sách vai cũng hiện số quyền trên từng dòng.
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "role_permissions",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new LinkedHashSet<>();

    protected Role() {
        // for JPA
    }

    public Role(String code, String name, String description, boolean systemRole, UserType roleType) {
        this.roleType = roleType;
        this.code = code;
        this.name = name;
        this.description = description;
        this.systemRole = systemRole;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isSystemRole() {
        return systemRole;
    }

    public UserType getRoleType() {
        return roleType;
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<Permission> permissions) {
        this.permissions.clear();
        this.permissions.addAll(permissions);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Role role)) {
            return false;
        }
        return id != null && id.equals(role.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
