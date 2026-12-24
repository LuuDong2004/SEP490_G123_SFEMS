package com.g123.sfems.module.organization.school.api.dto;

import java.math.BigDecimal;
import com.g123.sfems.domain.organization.DepartmentSource;
import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.Map;

/** Phản hồi của một trường. */
public record SchoolResponse(
        Long id,
        String code,
        String shortCode,
        String moetCode,
        String name,
        DepartmentSummary departmentOfEducation,
        /** Cơ quan quản lý được xác định bằng cách nào, chỉ đọc. */
        DepartmentSource departmentSource,
        EducationLevelSummary educationLevel,
        WardSummary ward,
        String wardText,
        String district,
        String address,
        String primaryColor,
        BigDecimal landArea,
        BigDecimal constructionArea,
        OrgStatus status,
        Instant createdAt,
        Instant updatedAt,
        /** Trường đã có thiết bị thì mã hai ký tự bị khoá, null khi không tính (danh sách). */
        Boolean shortCodeLocked,
        @JsonProperty("_can") Map<String, Boolean> can) {

    /** Cơ quan quản lý rút gọn. */
    public record DepartmentSummary(Long id, String code, String name, ManagingBodyType type) {
    }

    /** Phường/xã rút gọn. Trường chưa khớp với danh mục thì {@code ward} trống và {@code wardText} giữ chữ đã nhập. */
    public record WardSummary(Long id, String code, String name) {
    }

    /** Cấp học rút gọn. */
    public record EducationLevelSummary(Long id, String code, String name, String shortName) {
    }

    /** Không kèm quyền trên dòng, dùng khi trả lại bản ghi vừa xoá. */
    public static SchoolResponse from(School school) {
        return from(school, null);
    }

    public static SchoolResponse from(School school, RowLevelSecurity rowLevel) {
        return from(school, rowLevel, null);
    }

    public static SchoolResponse from(School school, RowLevelSecurity rowLevel, Boolean shortCodeLocked) {
        var department = school.getDepartmentOfEducation();
        var level = school.getEducationLevel();
        var ward = school.getWard();
        return new SchoolResponse(
                school.getId(),
                school.getCode(),
                school.getShortCode(),
                school.getMoetCode(),
                school.getName(),
                department == null
                        ? null
                        : new DepartmentSummary(
                                department.getId(), department.getCode(), department.getName(),
                                department.getType()),
                school.getDepartmentSource(),
                level == null
                        ? null
                        : new EducationLevelSummary(
                                level.getId(), level.getCode(), level.getName(), level.getShortName()),
                ward == null ? null : new WardSummary(ward.getId(), ward.getCode(), ward.getName()),
                school.getWardText(),
                school.getDistrict(),
                school.getAddress(),
                school.getPrimaryColor(),
                school.getLandArea(),
                school.getConstructionArea(),
                school.getStatus(),
                school.getCreatedAt(),
                school.getUpdatedAt(),
                shortCodeLocked,
                rowLevel == null ? Map.of() : rowLevel.capabilities(school));
    }
}
