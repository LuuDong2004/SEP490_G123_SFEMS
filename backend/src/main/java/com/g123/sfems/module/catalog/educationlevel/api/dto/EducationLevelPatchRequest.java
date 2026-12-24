package com.g123.sfems.module.catalog.educationlevel.api.dto;

import jakarta.validation.constraints.Size;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;

/** Payload sửa cấp học. Trường {@code null} là để nguyên, chuỗi rỗng ở ô tuỳ chọn là xoá giá trị. */
public record EducationLevelPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã")
        @Text(value = FieldRule.CODE, label = "Mã", max = 64)
        String code,

        @Size(min = 1, message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,

        @Text(value = FieldRule.SHORT_TEXT, label = "Tên rút gọn", max = 64)
        String shortName,

        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,

        Boolean active,

        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note) {
}
