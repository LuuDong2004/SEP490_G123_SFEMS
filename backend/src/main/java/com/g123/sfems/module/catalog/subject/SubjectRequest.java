package com.g123.sfems.module.catalog.subject;

import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;

/** Payload tạo môn học. */
public record SubjectRequest(
        // Máy chủ gán bằng mã môn dạy học, giá trị gửi lên bị bỏ qua.
        @Text(value = FieldRule.CODE, label = "Mã", max = 64)
        String code,
        @NotBlank(message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        @NotBlank(message = "Vui lòng nhập mã môn dạy học")
        @Pattern(regexp = "^\\d{2}$", message = "Mã môn dạy học gồm đúng hai chữ số")
        String teachingCode,
        @Valid
        List<SubjectLevelInput> educationLevels) implements CatalogInput {
}
