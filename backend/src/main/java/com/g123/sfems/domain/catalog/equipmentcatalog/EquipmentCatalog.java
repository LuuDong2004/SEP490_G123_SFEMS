package com.g123.sfems.domain.catalog.equipmentcatalog;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.domain.catalog.equipmenttype.EquipmentType;
import com.g123.sfems.domain.catalog.grade.Grade;
import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.catalog.unit.Unit;
import com.g123.sfems.domain.organization.School;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OrderBy;
import java.util.LinkedHashSet;
import java.util.Set;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/**
 * Danh mục thiết bị dạng cây, mỗi thiết bị của trường thuộc một nhóm. Service chặn vòng lặp cha con.
 * {@link #ownerSchool} trống là danh mục của Sở, mọi trường dùng. Có giá trị là thiết bị ngoài danh mục do riêng
 * trường đó thêm, khi đó {@link #origin} bắt buộc và trường khác không thấy.
 */
@Entity
@Table(name = "equipment_catalogs")
public class EquipmentCatalog extends CatalogEntity {

    /** Nhóm 4 của mã thiết bị dạy học: ký hiệu loại thiết bị chuẩn, 3 chữ in hoa. */
    @Column(name = "teaching_code", length = 3)
    private String teachingCode;

    /**
     * Nhóm cha. LAZY để nạp một nhóm không kéo theo cả chuỗi tổ tiên, chỗ nào cần thì
     * {@code EquipmentCatalogService.loadForResponse} nạp.
     * Các liên kết ở lớp này dùng SELECT riêng vì JOIN lồng nhiều tầng làm màn Thiết bị chậm hẳn.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "parent_id")
    private EquipmentCatalog parent;

    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "equipment_type_id")
    private EquipmentType equipmentType;

    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "subject_id")
    private Subject subject;

    /**
     * Các môn thêm ngoài môn chính ({@link #subject}), chỉ để tra cứu và hiển thị. Mã thiết bị và phép cộng theo môn
     * vẫn dùng môn chính. {@code SUBSELECT}: cả trang danh sách tốn một câu truy vấn cho mỗi bảng nối.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @Fetch(FetchMode.SUBSELECT)
    @JoinTable(name = "equipment_catalog_subjects",
            joinColumns = @JoinColumn(name = "catalog_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id"))
    @OrderBy("sortOrder ASC, id ASC")
    private Set<Subject> extraSubjects = new LinkedHashSet<>();

    public Set<Subject> getExtraSubjects() {
        return extraSubjects;
    }

    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "education_level_id")
    private EducationLevel educationLevel;

    /** Các cấp học thêm ngoài cấp chính ({@link #educationLevel}). */
    @ManyToMany(fetch = FetchType.LAZY)
    @Fetch(FetchMode.SUBSELECT)
    @JoinTable(name = "equipment_catalog_levels",
            joinColumns = @JoinColumn(name = "catalog_id"),
            inverseJoinColumns = @JoinColumn(name = "education_level_id"))
    @OrderBy("sortOrder ASC, id ASC")
    private Set<EducationLevel> extraLevels = new LinkedHashSet<>();

    public Set<EducationLevel> getExtraLevels() {
        return extraLevels;
    }

    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "grade_id")
    private Grade grade;

    /** Các khối lớp thêm ngoài khối chính ({@link #grade}). */
    @ManyToMany(fetch = FetchType.LAZY)
    @Fetch(FetchMode.SUBSELECT)
    @JoinTable(name = "equipment_catalog_grades",
            joinColumns = @JoinColumn(name = "catalog_id"),
            inverseJoinColumns = @JoinColumn(name = "grade_id"))
    @OrderBy("sortOrder ASC, id ASC")
    private Set<Grade> extraGrades = new LinkedHashSet<>();

    public Set<Grade> getExtraGrades() {
        return extraGrades;
    }

    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "unit_id")
    private Unit unit;

    @Column(length = 255)
    private String model;

    @Column(length = 255)
    private String manufacturer;

    @Enumerated(EnumType.STRING)
    @Column(name = "tracking_type", nullable = false, length = 20)
    private TrackingType trackingType = TrackingType.SERIAL;

    /**
     * Loại tài sản để hạch toán, khai ở nhóm để các thiết bị cùng nhóm không hạch toán khác nhau.
     * Trống thì form thiết bị không điền sẵn, người nhập tự chọn.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "asset_category", length = 30)
    private AssetCategory assetCategory;

    /** Vật lý, phần mềm hay hỗ trợ học tập. Đây là nhóm TB / PM / HL trong mã thiết bị. */
    @Enumerated(EnumType.STRING)
    @Column(name = "physical_or_digital", length = 30)
    private PhysicalDigitalType physicalOrDigital;

    /** Thuộc danh mục thiết bị tối thiểu theo thông tư hay không. */
    @Column(name = "minimum_required", nullable = false)
    private Boolean minimumRequired = Boolean.FALSE;

    /**
     * Mã trong danh mục do cấp trên ban hành. Tách khỏi {@code code} để đổi mã nội bộ không làm mất đường ghép số liệu.
     */
    @Column(name = "statistical_code", length = 64)
    private String statisticalCode;

    /** Căn cứ pháp lý của định mức, ví dụ "Thông tư 38/2011/TT-BGDĐT". */
    @Column(name = "legal_basis", length = 255)
    private String legalBasis;

    /** Mô tả, yêu cầu kỹ thuật. Với thiết bị tối thiểu là cột "Mô tả chi tiết" của phụ lục. */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** Đối tượng sử dụng, tách hai cờ vì nhiều thiết bị dùng cho cả giáo viên và học sinh. */
    @Column(name = "used_by_teacher", nullable = false)
    private Boolean usedByTeacher = Boolean.FALSE;

    @Column(name = "used_by_student", nullable = false)
    private Boolean usedByStudent = Boolean.FALSE;

    /** Trường sở hữu thiết bị ngoài danh mục, {@code null} là danh mục của Sở. */
    @ManyToOne(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @JoinColumn(name = "owner_school_id")
    private School ownerSchool;

    /** Nguồn gốc, bắt buộc khi {@link #ownerSchool} có giá trị (database có CHECK). */
    @Enumerated(EnumType.STRING)
    @Column(name = "origin", length = 30)
    private CatalogOrigin origin;

    /** Giáo viên tự làm. Có báo cáo riêng, không nằm trong danh mục mua sắm. */
    @Column(name = "self_made", nullable = false)
    private Boolean selfMade = Boolean.FALSE;

    public String getTeachingCode() {
        return teachingCode;
    }

    public void setTeachingCode(String teachingCode) {
        this.teachingCode = teachingCode;
    }

    public EquipmentCatalog getParent() {
        return parent;
    }

    public void setParent(EquipmentCatalog parent) {
        this.parent = parent;
    }

    public EquipmentType getEquipmentType() {
        return equipmentType;
    }

    public void setEquipmentType(EquipmentType equipmentType) {
        this.equipmentType = equipmentType;
    }

    public Subject getSubject() {
        return subject;
    }

    public void setSubject(Subject subject) {
        this.subject = subject;
    }

    public EducationLevel getEducationLevel() {
        return educationLevel;
    }

    public void setEducationLevel(EducationLevel educationLevel) {
        this.educationLevel = educationLevel;
    }

    public Grade getGrade() {
        return grade;
    }

    public void setGrade(Grade grade) {
        this.grade = grade;
    }

    public Unit getUnit() {
        return unit;
    }

    public void setUnit(Unit unit) {
        this.unit = unit;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public void setManufacturer(String manufacturer) {
        this.manufacturer = manufacturer;
    }

    public TrackingType getTrackingType() {
        return trackingType;
    }

    public void setTrackingType(TrackingType trackingType) {
        this.trackingType = trackingType == null ? TrackingType.SERIAL : trackingType;
    }

    public AssetCategory getAssetCategory() {
        return assetCategory;
    }

    public void setAssetCategory(AssetCategory assetCategory) {
        this.assetCategory = assetCategory;
    }

    public PhysicalDigitalType getPhysicalOrDigital() {
        return physicalOrDigital;
    }

    public void setPhysicalOrDigital(PhysicalDigitalType physicalOrDigital) {
        this.physicalOrDigital = physicalOrDigital;
    }

    public Boolean getMinimumRequired() {
        return minimumRequired;
    }

    public void setMinimumRequired(Boolean minimumRequired) {
        this.minimumRequired = Boolean.TRUE.equals(minimumRequired);
    }

    public String getStatisticalCode() {
        return statisticalCode;
    }

    public void setStatisticalCode(String statisticalCode) {
        this.statisticalCode = statisticalCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLegalBasis() {
        return legalBasis;
    }

    public void setLegalBasis(String legalBasis) {
        this.legalBasis = legalBasis;
    }

    public Boolean getUsedByTeacher() {
        return usedByTeacher;
    }

    public void setUsedByTeacher(Boolean usedByTeacher) {
        this.usedByTeacher = Boolean.TRUE.equals(usedByTeacher);
    }

    public Boolean getUsedByStudent() {
        return usedByStudent;
    }

    public void setUsedByStudent(Boolean usedByStudent) {
        this.usedByStudent = Boolean.TRUE.equals(usedByStudent);
    }

    public Boolean getSelfMade() {
        return selfMade;
    }

    public void setSelfMade(Boolean selfMade) {
        this.selfMade = Boolean.TRUE.equals(selfMade);
    }

    public School getOwnerSchool() {
        return ownerSchool;
    }

    public void setOwnerSchool(School ownerSchool) {
        this.ownerSchool = ownerSchool;
    }

    public CatalogOrigin getOrigin() {
        return origin;
    }

    public void setOrigin(CatalogOrigin origin) {
        this.origin = origin;
    }
}
