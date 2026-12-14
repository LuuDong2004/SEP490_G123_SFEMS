package com.g123.sfems.domain.security.rowlevel;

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
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Lịch sử thay đổi của chính sách phân quyền dòng, chỉ thêm.
 * Không có khoá ngoại tới {@code row_level_policy} và chép luôn tên người làm, để lịch sử còn đọc được sau khi
 * chính sách hoặc tài khoản bị xoá.
 */
@Entity
@Table(name = "row_level_policy_audit")
public class RowLevelPolicyAudit {

    public enum Operation {
        CREATE,
        UPDATE,
        DELETE,
        ENABLE,
        DISABLE,
        /** Hệ thống tự tắt lúc nạp vì chính sách không còn biên dịch được. */
        QUARANTINE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_id", nullable = false)
    private Long policyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Operation operation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_state", columnDefinition = "jsonb")
    private String beforeState;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_state", columnDefinition = "jsonb")
    private String afterState;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "actor_id")
    private User actor;

    /** Chép lại tên để dòng lịch sử còn đọc được khi tài khoản bị xoá. */
    @Column(name = "actor_name", nullable = false, length = 100)
    private String actorName;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected RowLevelPolicyAudit() {
        // for JPA
    }

    public RowLevelPolicyAudit(
            Long policyId, Operation operation, String beforeState, String afterState,
            User actor, String actorName) {
        this.policyId = policyId;
        this.operation = operation;
        this.beforeState = beforeState;
        this.afterState = afterState;
        this.actor = actor;
        this.actorName = actorName;
    }

    @PrePersist
    void onCreate() {
        if (occurredAt == null) {
            occurredAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getPolicyId() {
        return policyId;
    }

    public Operation getOperation() {
        return operation;
    }

    public String getBeforeState() {
        return beforeState;
    }

    public String getAfterState() {
        return afterState;
    }

    public User getActor() {
        return actor;
    }

    public String getActorName() {
        return actorName;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
