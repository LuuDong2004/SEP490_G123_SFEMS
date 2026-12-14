package com.g123.sfems.module.school.student;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.g123.sfems.domain.school.student.StudentGender;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.DateRule;
import com.g123.sfems.shared.validation.DateValue;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Body sửa học sinh. Ô null là giữ nguyên, riêng ngày sinh và giới tính thì null là xoá giá trị cũ,
 * vì form luôn gửi đủ hai ô này.
 */
public record StudentPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã học sinh")
        @Text(value = FieldRule.CODE, label = "Mã học sinh")
        String code,
        @Size(min = 1, message = "Vui lòng nhập họ và tên")
        @Text(value = FieldRule.PERSON_NAME, label = "Họ và tên", min = 2)
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        IdRef school,
        @JsonProperty("class")
        IdRef schoolClass,
        @DateValue(value = DateRule.PAST_OR_TODAY, label = "Ngày sinh")
        LocalDate birthDate,
        StudentGender gender) implements SchoolOwnedInput {
}
