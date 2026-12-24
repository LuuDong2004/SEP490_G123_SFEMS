package com.g123.sfems.module.school.facility;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Size;

/** Body sửa cơ sở. Ô null là giữ nguyên. */
public record CampusPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã cơ sở")
        @Text(value = FieldRule.CODE, label = "Mã cơ sở")
        String code,
        @Size(min = 1, message = "Vui lòng nhập tên cơ sở")
        @Text(value = FieldRule.NAME, label = "Tên cơ sở")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        IdRef school,
        Boolean primaryCampus,
        @Text(value = FieldRule.PHONE, label = "Số điện thoại")
        String phone,
        @Text(value = FieldRule.ADDRESS, label = "Địa chỉ")
        String address,
        /** Với cơ sở không phải trường chính: true là phân hiệu, false là điểm trường. */
        Boolean branch) implements SchoolOwnedInput {
}
