package com.g123.sfems.domain.catalog.base;

import com.g123.sfems.domain.base.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

/**
 * Phần chung của mọi danh mục dùng chung: mã, tên, thứ tự, cờ còn dùng, ghi chú.
 * Quy tắc đọc / ghi chung nằm ở {@code module/catalog/base}.
 */
@MappedSuperclass
public abstract class CatalogEntity extends BaseEntity {

    /** Mã danh mục, duy nhất trong bảng, không phân biệt hoa thường. */
    @Column(nullable = false, length = 64, unique = true)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    /** Thứ tự hiển thị, vì xếp theo tên có khi không đúng ("Khác" phải đứng cuối). */
    @Column(name = "sort_order")
    private Integer sortOrder;

    /** Còn dùng hay không. Ngưng dùng thì mục mất khỏi các ô chọn nhưng bản ghi cũ vẫn đọc được. */
    @Column(nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(length = 500)
    private String note;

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

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active == null ? Boolean.TRUE : active;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
