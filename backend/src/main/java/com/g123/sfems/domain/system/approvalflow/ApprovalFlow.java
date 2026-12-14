package com.g123.sfems.domain.system.approvalflow;

import com.g123.sfems.domain.base.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Luồng phê duyệt quản trị viên cấu hình cho một loại phiếu. Không có dòng thì dùng luồng mặc định ở
 * {@code ApprovalFlowType}.
 * {@code steps} là các bước theo thứ tự, cách nhau dấu phẩy ({@code SCHOOL,MANAGING_BODY}). Rỗng là trình xong thì
 * duyệt xong.
 */
@Entity
@Table(name = "approval_flows")
public class ApprovalFlow extends BaseEntity {

    @Column(nullable = false, length = 60, unique = true)
    private String resource;

    @Column(nullable = false, length = 100)
    private String steps = "";

    @Column(length = 500)
    private String note;

    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public String getSteps() {
        return steps;
    }

    public void setSteps(String steps) {
        this.steps = steps == null ? "" : steps;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
