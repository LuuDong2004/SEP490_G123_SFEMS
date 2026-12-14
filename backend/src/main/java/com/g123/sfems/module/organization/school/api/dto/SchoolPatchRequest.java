package com.g123.sfems.module.organization.school.api.dto;

import java.math.BigDecimal;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Payload sửa trường. {@code null} là để nguyên, chuỗi rỗng ở ô văn bản tuỳ chọn là xoá giá trị. */
public record SchoolPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã trường")
        @Text(value = FieldRule.CODE, label = "Mã trường")
        String code,

        @Size(min = 1, message = "Vui lòng nhập tên trường")
        @Text(value = FieldRule.NAME, label = "Tên trường")
        String name,

        @Valid
        DepartmentOfEducationRef departmentOfEducation,

        EducationLevelRef educationLevel,

        @Pattern(
                regexp = "^$|^[A-Za-z0-9]{2}$",
                message = "Mã hai ký tự của trường phải đúng 2 ký tự chữ hoặc số")
        String shortCode,

        /** Mã định danh cơ sở giáo dục của Bộ GD&ĐT. */
        @Text(value = FieldRule.CODE, label = "Mã định danh Bộ GD&ĐT", max = 20)
        String moetCode,

        // Không đặt @Size ở đây: ward là record, không có bộ kiểm @Size nên mọi lần lưu sẽ lỗi 500 (HV000030).
        WardRef ward,

        @Text(value = FieldRule.ADDRESS, label = "Địa chỉ")
        String address,

        @Pattern(
                regexp = "^$|^#[0-9A-Fa-f]{6}$",
                message = "Màu chủ đạo phải có dạng #RRGGBB")
        String primaryColor,

        @Num(value = NumberRule.AREA, label = "Diện tích đất")
        BigDecimal landArea,

        @Num(value = NumberRule.AREA, label = "Diện tích xây dựng")
        BigDecimal constructionArea,

        OrgStatus status) {
}
