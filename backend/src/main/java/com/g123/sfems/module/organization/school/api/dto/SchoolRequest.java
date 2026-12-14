package com.g123.sfems.module.organization.school.api.dto;

import java.math.BigDecimal;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Payload tạo trường. */
public record SchoolRequest(
        // Để trống thì hệ thống cấp theo quy tắc sinh mã của trường.
        @Text(value = FieldRule.CODE, label = "Mã trường")
        String code,

        @NotBlank(message = "Vui lòng nhập tên trường")
        @Text(value = FieldRule.NAME, label = "Tên trường")
        String name,

        /** Cơ quan quản lý, để trống là chưa xác định. Không tự gán Sở vì Sở không quản lý trực tiếp TH, THCS. */
        @Valid
        DepartmentOfEducationRef departmentOfEducation,

        /** Bắt buộc, kiểm ở {@code SchoolService.create}. */
        EducationLevelRef educationLevel,

        /**
         * Mã hai ký tự của trường, dùng trong mã thiết bị. Khác với mã định danh của Bộ ({@code moetCode}).
         * Mẫu phải nhận chuỗi rỗng vì form gửi ô chưa nhập là chuỗi rỗng, không phải {@code null}.
         */
        @Pattern(
                regexp = "^$|^[A-Za-z0-9]{2}$",
                message = "Mã hai ký tự của trường phải đúng 2 ký tự chữ hoặc số")
        String shortCode,

        /** Mã định danh cơ sở giáo dục của Bộ GD&ĐT, để trống được vì trường mới có thể chưa có mã. */
        @Text(value = FieldRule.CODE, label = "Mã định danh Bộ GD&ĐT", max = 20)
        String moetCode,

        // Không đặt @Size ở đây: ward là record, không có bộ kiểm @Size nên mọi lần lưu sẽ lỗi 500 (HV000030).
        WardRef ward,

        @Text(value = FieldRule.ADDRESS, label = "Địa chỉ")
        String address,

        // Nhận chuỗi rỗng vì form gửi ô màu chưa chọn là chuỗi rỗng.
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
