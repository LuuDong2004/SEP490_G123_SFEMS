package com.g123.sfems.module.school.facility;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;

/** Body tạo cơ sở. */
public record CampusRequest(
        // Để trống thì hệ thống tự cấp mã.
        @Text(value = FieldRule.CODE, label = "Mã cơ sở")
        String code,
        @NotBlank(message = "Vui lòng nhập tên")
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
