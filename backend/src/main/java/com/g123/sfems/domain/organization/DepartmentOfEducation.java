package com.g123.sfems.domain.organization;

import com.g123.sfems.domain.base.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Cơ quan quản lý của trường: Sở GD&amp;ĐT, UBND hoặc cơ quan khác, phân biệt bằng {@link #type}. */
@Entity
@Table(name = "departments_of_education")
public class DepartmentOfEducation extends BaseEntity {

    /** Mã cơ quan, ví dụ {@code SGD-HCM}. Duy nhất, không phân biệt hoa thường. */
    @Column(nullable = false, length = 64, unique = true)
    private String code;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(length = 128)
    private String province;

    @Column(length = 500)
    private String address;

    /** Sở, UBND hay cơ quan khác. Không đặt mặc định vì loại sai sẽ kéo theo phạm vi dữ liệu sai mà không ai thấy. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ManagingBodyType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrgStatus status = OrgStatus.ACTIVE;

    protected DepartmentOfEducation() {
        // JPA
    }

    public DepartmentOfEducation(String code, String name, ManagingBodyType type) {
        this.code = code;
        this.name = name;
        this.type = type;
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

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public ManagingBodyType getType() {
        return type;
    }

    public void setType(ManagingBodyType type) {
        this.type = type;
    }

    public OrgStatus getStatus() {
        return status;
    }

    public void setStatus(OrgStatus status) {
        this.status = status == null ? OrgStatus.ACTIVE : status;
    }
}
