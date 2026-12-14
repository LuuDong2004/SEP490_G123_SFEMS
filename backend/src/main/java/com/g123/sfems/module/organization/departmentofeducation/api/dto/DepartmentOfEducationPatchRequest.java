package com.g123.sfems.module.organization.departmentofeducation.api.dto;

import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Size;

/** Payload sửa cơ quan quản lý. {@code null} là để nguyên, chuỗi rỗng ở ô tuỳ chọn là xoá giá trị. */
public record DepartmentOfEducationPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã")
        @Text(value = FieldRule.CODE, label = "Mã")
        String code,

        @Size(min = 1, message = "Vui lòng nhập tên đơn vị")
        @Text(value = FieldRule.NAME, label = "Tên đơn vị")
        String name,

        @Text(value = FieldRule.SHORT_TEXT, label = "Tỉnh/Thành phố", max = 128)
        String province,

        @Text(value = FieldRule.ADDRESS, label = "Địa chỉ")
        String address,

        ManagingBodyType type,

        OrgStatus status) {
}
