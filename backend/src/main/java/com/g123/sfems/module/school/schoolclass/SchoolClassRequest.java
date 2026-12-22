package com.g123.sfems.module.school.schoolclass;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Body tạo lớp học. {@code code} là tên ngắn của lớp, ví dụ 6A1. */
public record SchoolClassRequest(
        @NotBlank(message = "Vui lòng nhập tên lớp")
        @Text(value = FieldRule.SHORT_TEXT, label = "Tên lớp", max = 64)
        @Pattern(regexp = "^[\\p{L}\\p{N}._-][\\p{L}\\p{N}._ /-]*$",
                message = "Tên lớp chỉ gồm chữ, số, khoảng trắng, dấu chấm, gạch chéo, gạch dưới và gạch nối")
        String code,
        @NotBlank(message = "Vui lòng nhập tên hiển thị")
        @Text(value = FieldRule.NAME, label = "Tên hiển thị")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        IdRef school,
        @NotNull(message = "Vui lòng chọn khối lớp")
        IdRef grade,
        @NotNull(message = "Vui lòng chọn năm học")
        IdRef schoolYear,
        IdRef homeroomTeacher,
        IdRef room,
        @Num(value = NumberRule.COUNT, label = "Sĩ số")
        @Max(value = 200, message = "Sĩ số tối đa 200")
        Integer studentCount) implements SchoolOwnedInput {
}
