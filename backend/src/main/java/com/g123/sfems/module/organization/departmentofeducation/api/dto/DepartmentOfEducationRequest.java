package com.g123.sfems.module.organization.departmentofeducation.api.dto;

import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Payload tạo cơ quan quản lý. */
public record DepartmentOfEducationRequest(
        @NotBlank(message = "Vui lòng nhập mã")
        @Text(value = FieldRule.CODE, label = "Mã")
        String code,

        @NotBlank(message = "Vui lòng nhập tên đơn vị")
        @Text(value = FieldRule.NAME, label = "Tên đơn vị")
        String name,

        @Text(value = FieldRule.SHORT_TEXT, label = "Tỉnh/Thành phố", max = 128)
        String province,

        @Text(value = FieldRule.ADDRESS, label = "Địa chỉ")
        String address,

        /**
         * Sở, UBND hay cơ quan khác. Không có mặc định, vì loại này quyết định phạm vi dữ liệu của các tài khoản thuộc cơ quan.
         */
        @NotNull(message = "Vui lòng chọn loại cơ quan")
        ManagingBodyType type,

        OrgStatus status) {
}
