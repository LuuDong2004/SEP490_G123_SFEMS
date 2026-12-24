package com.g123.sfems.domain.base;

import com.g123.sfems.shared.security.CurrentUser;
import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.Instant;
import java.util.Objects;

/**
 * Khoá chính và vết tạo / sửa dùng chung cho mọi entity nghiệp vụ.
 * Không có cột xoá mềm: bản ghi còn được tham chiếu thì khoá ngoại chặn xoá.
 */
@MappedSuperclass
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    /**
     * Id tài khoản đã tạo bản ghi, {@code null} khi không có ai đăng nhập (khởi động, job theo lịch).
     * Để {@code Long} thay vì quan hệ tới User để lúc ghi không phải truy vấn thêm bảng tài khoản.
     */
    @Column(name = "created_by_id", updatable = false)
    private Long createdById;

    @Column(name = "updated_by_id")
    private Long updatedById;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (createdById == null) {
            createdById = CurrentUser.id().orElse(null);
        }
    }

    /** Đánh dấu bản ghi vừa đổi kể cả khi chỉ dòng con đổi, để kiểm xung đột khi hai người cùng sửa. */
    public void touch() {
        onUpdate();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
        updatedById = CurrentUser.id().orElse(null);
    }

    public Long getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getCreatedById() {
        return createdById;
    }

    public Long getUpdatedById() {
        return updatedById;
    }

    /**
     * So bằng khoá chính, entity chưa lưu chỉ bằng chính nó.
     * Dùng {@code getClass()} thay cho {@code instanceof} để hai entity khác bảng trùng id không bị coi là bằng nhau.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        return id != null && id.equals(((BaseEntity) other).id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
