package com.g123.sfems.domain.system.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Nhật ký một thao tác làm thay đổi dữ liệu hoặc một lần xuất dữ liệu. Chỉ đọc qua JPA.
 * {@code ActivityLogInterceptor} ghi bằng INSERT sau khi response xong, để lỗi ghi nhật ký không làm hỏng thao tác.
 */
@Entity
@Table(name = "activity_logs")
public class ActivityLog {

    @Id
    private Long id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_name", length = 150)
    private String actorName;

    @Column(nullable = false, length = 10)
    private String method;

    @Column(nullable = false, length = 500)
    private String path;

    @Column(length = 60)
    private String resource;

    @Column(name = "record_id")
    private Long recordId;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(name = "status_code", nullable = false)
    private Integer statusCode;

    @Column(length = 64)
    private String ip;

    /** Định dạng của lần xuất: XLSX, PDF hoặc CSV. Trống với thao tác khác. */
    @Column(name = "export_format", length = 10)
    private String exportFormat;

    @Column(name = "row_count")
    private Integer rowCount;

    /** Phạm vi, bộ lọc của lần xuất. */
    @Column(length = 1000)
    private String detail;

    public Long getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public String getResource() {
        return resource;
    }

    public Long getRecordId() {
        return recordId;
    }

    public String getAction() {
        return action;
    }

    public Integer getStatusCode() {
        return statusCode;
    }

    public String getIp() {
        return ip;
    }

    public String getExportFormat() {
        return exportFormat;
    }

    public Integer getRowCount() {
        return rowCount;
    }

    public String getDetail() {
        return detail;
    }
}
