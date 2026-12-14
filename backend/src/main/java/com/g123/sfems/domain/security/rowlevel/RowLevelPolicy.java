package com.g123.sfems.domain.security.rowlevel;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Một chính sách phân quyền dòng sửa được trên màn quản trị. Phần khai trong code nằm ở các bean
 * {@code RowLevelPolicySet}.
 * {@link #getScope()} giữ JSON của {@code ScopeTree}. Cây không biên dịch được thì bị tắt lúc nạp, dòng vẫn đọc được.
 */
@Entity
@Table(name = "row_level_policy")
public class RowLevelPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private PolicyKind kind;

    /** Vai được mở rộng phạm vi, chỉ {@code null} với {@link PolicyKind#FILTER}. Xoá vai thì xoá luôn chính sách. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "role_id")
    private Role role;

    /** Tên resource, ví dụ {@code schools}. */
    @Column(nullable = false, length = 64)
    private String resource;

    /** {@code read}, {@code write} hoặc {@code delete}, kiểm trong code chứ không bằng ràng buộc database. */
    @Column(nullable = false, length = 16)
    private String action;

    @Column(nullable = false, length = 160)
    private String name;

    /** Tên nhóm tự do, chỉ để màn quản trị gom nhóm. */
    @Column(name = "policy_group", length = 64)
    private String policyGroup;

    @Column(length = 500)
    private String description;

    /** Cây điều kiện dạng JSON. {@code {"all":[]}} là cây rỗng, tức không giới hạn. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String scope;

    /**
     * Điều kiện trên trạng thái của dòng sau khi ghi, {@code null} là dùng lại {@link #scope}.
     * Tách riêng cho trường hợp như "được sửa bản nháp": nếu áp cả sau khi ghi thì không ai chuyển được nháp sang
     * trạng thái khác. Chỉ có nghĩa với {@code write}.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "check_scope", columnDefinition = "jsonb")
    private String checkScope;

    @Column(nullable = false)
    private boolean enabled = true;

    /** Lý do chính sách bị tắt lúc nạp (ví dụ cột đã đổi). Tắt riêng dòng lỗi để ứng dụng vẫn khởi động được. */
    @Column(name = "invalid_reason", length = 500)
    private String invalidReason;

    /** Người tạo. Xoá tài khoản thì cột này về {@code null}. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "updated_by_id")
    private User updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected RowLevelPolicy() {
        // for JPA
    }

    public RowLevelPolicy(PolicyKind kind, Role role, String resource, String action, String name, String scope) {
        this.kind = kind;
        this.role = role;
        this.resource = resource;
        this.action = action;
        this.name = name;
        this.scope = scope;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public PolicyKind getKind() {
        return kind;
    }

    public void setKind(PolicyKind kind) {
        this.kind = kind;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPolicyGroup() {
        return policyGroup;
    }

    public void setPolicyGroup(String policyGroup) {
        this.policyGroup = policyGroup;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }

    /** {@code null} khi kiểm sau khi ghi dùng lại {@link #getScope()}. */
    public String getCheckScope() {
        return checkScope;
    }

    public void setCheckScope(String checkScope) {
        this.checkScope = checkScope;
    }

    /** Cây điều kiện thực sự áp cho trạng thái sau khi ghi. */
    public String effectiveCheckScope() {
        return checkScope == null ? scope : checkScope;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getInvalidReason() {
        return invalidReason;
    }

    public void setInvalidReason(String invalidReason) {
        this.invalidReason = invalidReason;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
    }

    public User getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(User updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RowLevelPolicy policy)) {
            return false;
        }
        return id != null && id.equals(policy.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
