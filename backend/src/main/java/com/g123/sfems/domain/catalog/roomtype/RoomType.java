package com.g123.sfems.domain.catalog.roomtype;

import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.catalog.facilitygroup.FacilityGroup;
import com.g123.sfems.domain.catalog.base.SystemKeyed;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Loại CSVC theo danh mục của Sở: phòng học, phòng bộ môn, thư viện, sân, cổng… Mỗi loại thuộc một khối.
 * {@link #functional} đánh dấu phòng bộ môn, phòng chức năng.
 * {@link #schoolId} có giá trị là loại ngoài danh mục do trường thêm, chỉ trường đó và Sở thấy.
 */
@Entity
@Table(name = "room_types")
public class RoomType extends CatalogEntity implements SystemKeyed {

    /** Mã chữ cố định mà nghiệp vụ dựa vào. Chỉ đọc, {@code null} với mục thêm sau. */
    @Column(name = "system_key", length = 64, insertable = false, updatable = false)
    private String systemKey;

    @Override
    public String getSystemKey() {
        return systemKey;
    }

    /** Loại phòng, nhà. */
    public static final String ROOM = "ROOM";
    /** Khu vực, công trình không phải phòng: sân, cổng, hàng rào, khu vệ sinh, khu để xe, bể bơi. */
    public static final String AREA = "AREA";

    /** Nhóm phòng ghi tự do, giữ cho dữ liệu cũ. Nay dùng khối CSVC {@link #group}. */
    @Column(name = "room_group", length = 64)
    private String roomGroup;

    /**
     * Một cấp học, giữ cho dữ liệu cũ. Nay dùng {@link #levels}.
     * {@code EAGER} vì DTO được dựng sau khi transaction đã đóng ({@code open-in-view=false}).
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "education_level_id")
    private EducationLevel educationLevel;

    /** Khối CSVC. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "group_id")
    private FacilityGroup group;

    @Column(name = "kind", length = 10, nullable = false)
    private String kind = ROOM;

    /** Cấp áp dụng, trống là mọi cấp. Xem {@code FacilityLevels}. */
    @Column(name = "levels", length = 40)
    private String levels;

    /** Thuộc danh mục theo văn bản do Sở quản lý. {@code false} là loại ngoài danh mục. */
    @Column(name = "standard", nullable = false)
    private boolean standard;

    @Column(name = "legal_basis", length = 255)
    private String legalBasis;

    @Column(name = "functional", nullable = false)
    private boolean functional;

    @Column(name = "school_id")
    private Long schoolId;

    /** Thông số riêng của loại, dạng [{key, label, unit, type}]. Phòng thuộc loại này khai các ô đó. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "params", columnDefinition = "jsonb", nullable = false)
    private List<Map<String, String>> params = new ArrayList<>();

    public String getRoomGroup() {
        return roomGroup;
    }

    public void setRoomGroup(String roomGroup) {
        this.roomGroup = roomGroup;
    }

    public EducationLevel getEducationLevel() {
        return educationLevel;
    }

    public void setEducationLevel(EducationLevel educationLevel) {
        this.educationLevel = educationLevel;
    }

    public FacilityGroup getGroup() {
        return group;
    }

    public void setGroup(FacilityGroup group) {
        this.group = group;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getLevels() {
        return levels;
    }

    public void setLevels(String levels) {
        this.levels = levels;
    }

    public boolean isStandard() {
        return standard;
    }

    public void setStandard(boolean standard) {
        this.standard = standard;
    }

    public String getLegalBasis() {
        return legalBasis;
    }

    public void setLegalBasis(String legalBasis) {
        this.legalBasis = legalBasis;
    }

    public boolean isFunctional() {
        return functional;
    }

    public void setFunctional(boolean functional) {
        this.functional = functional;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(Long schoolId) {
        this.schoolId = schoolId;
    }

    public List<Map<String, String>> getParams() {
        return params;
    }

    public void setParams(List<Map<String, String>> params) {
        this.params = params;
    }
}
