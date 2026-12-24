package com.g123.sfems.domain.security.user;

import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.domain.security.role.Role;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.annotations.DynamicUpdate;

/**
 * Tài khoản đăng nhập. Bảng {@code users} giữ phần đăng nhập, phần riêng của từng loại ở ba lớp con
 * {@link SystemUser}, {@link SoUser}, {@link SchoolUser}. Loại cố định từ lúc tạo, tạo bằng {@link #create}.
 * {@code @DynamicUpdate} để chỉ ghi cột đã đổi: {@code LoginGuard} và {@code EmailMfaService} ghi trong giao dịch
 * riêng, ghi cả hàng sẽ đè mất số lần sai và trạng thái mã email của chúng.
 */
@Entity
@DynamicUpdate
@Table(name = "users")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "user_type", discriminatorType = DiscriminatorType.STRING, length = 16)
public abstract class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String username;

    @Column(nullable = false, length = 255, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    /** Lần đặt / đổi mật khẩu gần nhất, dùng để nhắc đổi định kỳ. */
    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserStatus status = UserStatus.ACTIVE;

    // EAGER: danh sách tài khoản hiện vai trên từng dòng, đăng nhập cần mọi quyền của mọi vai.
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** Số lần nhập sai mã email liên tiếp. Đủ 5 thì khoá nhập mã 5 phút ({@code mfaLockedUntil}). */
    @Column(name = "mfa_failed_attempts", nullable = false)
    private int mfaFailedAttempts;

    @Column(name = "mfa_locked_until")
    private Instant mfaLockedUntil;

    /** Số lần sai mật khẩu liên tiếp. Đủ 5 thì khoá tạm ({@code loginLockedUntil}) và đếm lại từ 0. */
    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "login_locked_until")
    private Instant loginLockedUntil;

    /** Xác thực qua email: mã 6 số gửi tới {@code email} mỗi lần đăng nhập. */
    @Column(name = "mfa_email", nullable = false)
    private boolean mfaEmail;

    /** Băm SHA-256 của mã email đang chờ nhập, không lưu mã gốc. */
    @Column(name = "email_code_hash", length = 64)
    private String emailCodeHash;

    @Column(name = "email_code_expires_at")
    private Instant emailCodeExpiresAt;

    @Column(name = "email_code_sent_at")
    private Instant emailCodeSentAt;

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public void setFailedLoginCount(int failedLoginCount) {
        this.failedLoginCount = failedLoginCount;
    }

    public Instant getLoginLockedUntil() {
        return loginLockedUntil;
    }

    public void setLoginLockedUntil(Instant loginLockedUntil) {
        this.loginLockedUntil = loginLockedUntil;
    }

    public boolean isMfaEmail() {
        return mfaEmail;
    }

    public void setMfaEmail(boolean mfaEmail) {
        this.mfaEmail = mfaEmail;
    }

    public String getEmailCodeHash() {
        return emailCodeHash;
    }

    public void setEmailCodeHash(String emailCodeHash) {
        this.emailCodeHash = emailCodeHash;
    }

    public Instant getEmailCodeExpiresAt() {
        return emailCodeExpiresAt;
    }

    public void setEmailCodeExpiresAt(Instant emailCodeExpiresAt) {
        this.emailCodeExpiresAt = emailCodeExpiresAt;
    }

    public Instant getEmailCodeSentAt() {
        return emailCodeSentAt;
    }

    public void setEmailCodeSentAt(Instant emailCodeSentAt) {
        this.emailCodeSentAt = emailCodeSentAt;
    }

    public int getMfaFailedAttempts() {
        return mfaFailedAttempts;
    }

    public void setMfaFailedAttempts(int mfaFailedAttempts) {
        this.mfaFailedAttempts = mfaFailedAttempts;
    }

    public Instant getMfaLockedUntil() {
        return mfaLockedUntil;
    }

    public void setMfaLockedUntil(Instant mfaLockedUntil) {
        this.mfaLockedUntil = mfaLockedUntil;
    }

    protected User() {
        // for JPA
    }

    /**
     * Tạo tài khoản đúng lớp của {@code type}: SCHOOL cần {@code school}, SO cần {@code managingBody}, SYSTEM không cần
     * đơn vị. Thừa hoặc thiếu đơn vị thì ném lỗi.
     */
    public static User create(UserType type, String username, String email, String passwordHash, String fullName,
            UserStatus status, School school, DepartmentOfEducation managingBody) {
        boolean needsSchool = type == UserType.SCHOOL;
        boolean needsBody = type == UserType.SO;
        if (needsSchool != (school != null) || needsBody != (managingBody != null)) {
            throw new IllegalArgumentException("Đơn vị không khớp loại tài khoản " + type);
        }
        return switch (type) {
            case SYSTEM -> new SystemUser(username, email, passwordHash, fullName, status);
            case SO -> new SoUser(username, email, passwordHash, fullName, status, managingBody);
            case SCHOOL -> new SchoolUser(username, email, passwordHash, fullName, status, school);
        };
    }

    /** Loại tài khoản, cố định theo lớp con. */
    public abstract UserType getUserType();

    protected User(String username, String email, String passwordHash, String fullName, UserStatus status) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.passwordChangedAt = Instant.now();
        this.fullName = fullName;
        this.status = status;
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

    /** Mọi mã quyền của tài khoản, gộp từ các vai. */
    public Set<String> permissionCodes() {
        Set<String> codes = new TreeSet<>();
        for (Role role : roles) {
            for (Permission permission : role.getPermissions()) {
                codes.add(permission.getCode());
            }
        }
        return codes;
    }

    /** Mã các vai của tài khoản. */
    public Set<String> roleCodes() {
        Set<String> codes = new TreeSet<>();
        for (Role role : roles) {
            codes.add(role.getCode());
        }
        return codes;
    }

    /** Chỉ tài khoản đang hoạt động mới đăng nhập được. */
    public boolean canSignIn() {
        return status == UserStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** Nhận mật khẩu đã băm, việc băm do service làm. */
    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordChangedAt = Instant.now();
        this.passwordHash = passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public void setRoles(Set<Role> roles) {
        this.roles.clear();
        this.roles.addAll(roles);
    }

    /**
     * Trường của tài khoản, chỉ {@link SchoolUser} có, loại khác trả {@code null}. Dùng khi phải xử lý mọi loại tài khoản.
     */
    public School schoolOrNull() {
        return null;
    }

    /** Cơ quan quản lý, chỉ {@link SoUser} có, loại khác trả {@code null}. */
    public DepartmentOfEducation managingBodyOrNull() {
        return null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Instant lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof User user)) {
            return false;
        }
        return id != null && id.equals(user.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
