package com.g123.sfems.module.catalog.base.dto;

import jakarta.validation.constraints.Size;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;

/** Payload sửa danh mục. Trường {@code null} là để nguyên, ghi chú gửi chuỗi rỗng là xoá. */
public record CatalogPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã")
        @Text(value = FieldRule.CODE, label = "Mã", max = 64)
        String code,

        @Size(min = 1, message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,

        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,

        Boolean active,

        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note) implements CatalogInput {
}
