package com.g123.sfems.domain.organization;

import java.math.BigDecimal;
import com.g123.sfems.domain.base.BaseEntity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.catalog.ward.Ward;
import com.g123.sfems.shared.security.rowlevel.RowLevelResource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Trường học, gốc phân quyền dòng: hầu hết dữ liệu nghiệp vụ trỏ về đây, người dùng chỉ thấy dòng của trường mình.
 * Luật phân quyền trên chính bảng này khai ở
 * {@link com.g123.sfems.module.organization.school.security.SchoolRowLevelPolicies}.
 */
@RowLevelResource("schools")
@Entity
@Table(name = "schools")
public class School extends BaseEntity {

    /**
     * Cơ quan quản lý: Sở với THPT, UBND phường / xã với Tiểu học và THCS.
     * Rỗng nghĩa là chưa xác định. Khi đó phân quyền dòng theo cơ quan sẽ từ chối, không UBND nào thấy trường này.
     * {@code EAGER} vì DTO được dựng sau khi transaction đã đóng ({@code open-in-view=false}).
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "department_of_education_id")
    private DepartmentOfEducation departmentOfEducation;

    /** Cấp học. Có thể rỗng vì có trường liên cấp và dữ liệu nhập về chưa xác định cấp. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "education_level_id")
    private EducationLevel educationLevel;

    /** Mã trường, duy nhất toàn hệ thống. */
    @Column(nullable = false, length = 64, unique = true)
    private String code;

    /**
     * Mã định danh của Bộ GD&amp;ĐT trên CSDL ngành, 20 ký tự, duy nhất toàn quốc. Dùng để ghép dữ liệu với CSDL ngành.
     * Rỗng nghĩa là trường chưa có mã trên CSDL ngành.
     */
    @Column(name = "moet_code", length = 20, unique = true)
    private String moetCode;

    /**
     * Mã hai ký tự của trường, là phần {@code TR} trong mã thiết bị {@code TT.TR.MH.LT.ST.NC}.
     * Mã nội bộ, khác mã của Bộ ở {@link #moetCode}.
     */
    @Column(name = "short_code", length = 2)
    private String shortCode;

    @Column(nullable = false, length = 255)
    private String name;

    /** Phường / xã. Từ 2025 TP.HCM không còn cấp quận / huyện. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    /**
     * Tên địa bàn ghi trong tệp nhập khi chưa ghép được với danh mục phường / xã, để đối chiếu sau.
     * Form sửa trường không ghi cột này, chỉ ghi {@link #ward}.
     */
    @Column(name = "ward_text", length = 128)
    private String wardText;

    /**
     * Quận / huyện trước 01/07/2025, dùng làm địa bàn khi trường chưa có {@link #ward}.
     * Là dữ liệu lịch sử nên không có khoá ngoại.
     */
    @Column(length = 128)
    private String district;

    @Column(length = 500)
    private String address;

    /** Màu chủ đạo cho nhãn in và biểu trưng của trường, dạng {@code #RRGGBB}. */
    @Column(name = "primary_color", length = 20)
    private String primaryColor;

    /** Diện tích đất, diện tích xây dựng (m²), dùng cho biểu số liệu CSVC. */
    @Column(name = "land_area", precision = 12, scale = 2)
    private BigDecimal landArea;

    @Column(name = "construction_area", precision = 12, scale = 2)
    private BigDecimal constructionArea;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrgStatus status = OrgStatus.ACTIVE;

    /**
     * {@link #departmentOfEducation} được xác định bằng cách nào. Rỗng khi chưa có cơ quan quản lý hoặc do người dùng chọn.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "department_source", length = 32)
    private DepartmentSource departmentSource;

    protected School() {
        // JPA
    }

    public School(DepartmentOfEducation departmentOfEducation, String code, String name) {
        this.departmentOfEducation = departmentOfEducation;
        this.code = code;
        this.name = name;
    }

    public DepartmentOfEducation getDepartmentOfEducation() {
        return departmentOfEducation;
    }

    public void setDepartmentOfEducation(DepartmentOfEducation departmentOfEducation) {
        this.departmentOfEducation = departmentOfEducation;
    }

    public EducationLevel getEducationLevel() {
        return educationLevel;
    }

    public void setEducationLevel(EducationLevel educationLevel) {
        this.educationLevel = educationLevel;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getMoetCode() {
        return moetCode;
    }

    public void setMoetCode(String moetCode) {
        this.moetCode = moetCode;
    }

    public String getShortCode() {
        return shortCode;
    }

    public void setShortCode(String shortCode) {
        this.shortCode = shortCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Ward getWard() {
        return ward;
    }

    public void setWard(Ward ward) {
        this.ward = ward;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    /** Tên địa bàn trong tệp nhập khi chưa ghép được với danh mục. */
    public String getWardText() {
        return wardText;
    }

    /** Chỉ dùng khi nhập trường từ tệp. */
    public void setWardText(String wardText) {
        this.wardText = wardText;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public void setPrimaryColor(String primaryColor) {
        this.primaryColor = primaryColor;
    }

    public DepartmentSource getDepartmentSource() {
        return departmentSource;
    }

    public void setDepartmentSource(DepartmentSource departmentSource) {
        this.departmentSource = departmentSource;
    }

    public OrgStatus getStatus() {
        return status;
    }

    public void setStatus(OrgStatus status) {
        this.status = status == null ? OrgStatus.ACTIVE : status;
    }

    public BigDecimal getLandArea() {
        return landArea;
    }

    public void setLandArea(BigDecimal landArea) {
        this.landArea = landArea;
    }

    public BigDecimal getConstructionArea() {
        return constructionArea;
    }

    public void setConstructionArea(BigDecimal constructionArea) {
        this.constructionArea = constructionArea;
    }
}
