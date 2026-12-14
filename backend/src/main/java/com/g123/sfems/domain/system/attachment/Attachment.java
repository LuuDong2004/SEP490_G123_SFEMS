package com.g123.sfems.domain.system.attachment;

import com.g123.sfems.domain.base.BaseEntity;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;

/**
 * Một tệp gắn vào một bản ghi (hoá đơn, biên bản, ảnh thiết bị…) bằng cặp {@code (resource, recordId)}.
 * Ai đọc, ai sửa được tệp do bản ghi gốc quyết định, xem {@code RecordAccess}.
 * Danh sách tệp đọc bằng projection, không nạp {@link #data}.
 */
@Entity
@Table(name = "attachments")
public class Attachment extends BaseEntity {

    @Column(nullable = false, length = 60)
    private String resource;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    /** Nội dung của tệp cũ, lưu trước khi dùng MinIO. Tệp mới để null và dùng {@link #storageKey}. */
    @Basic(fetch = FetchType.LAZY)
    private byte[] data;

    /** Khoá của tệp trong bucket MinIO. */
    @Column(name = "storage_key", length = 300)
    private String storageKey;

    @Column(length = 255)
    private String note;

    /** Ảnh đại diện của bản ghi, mỗi bản ghi tối đa một (database có unique index). */
    @Column(name = "is_cover", nullable = false)
    private boolean cover;

    /** Khung cắt vuông của ảnh đại diện: "x,y,zoom", tâm tính theo %, zoom từ 1. Ảnh gốc giữ nguyên. */
    @Column(name = "cover_crop", length = 100)
    private String coverCrop;

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
    }

    public boolean isCover() {
        return cover;
    }

    public void setCover(boolean cover) {
        this.cover = cover;
    }

    public String getCoverCrop() {
        return coverCrop;
    }

    public void setCoverCrop(String coverCrop) {
        this.coverCrop = coverCrop;
    }

    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public Long getRecordId() {
        return recordId;
    }

    public void setRecordId(Long recordId) {
        this.recordId = recordId;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public byte[] getData() {
        return data;
    }

    public void setData(byte[] data) {
        this.data = data;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
