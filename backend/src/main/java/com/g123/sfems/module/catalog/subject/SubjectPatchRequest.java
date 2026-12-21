package com.g123.sfems.module.catalog.subject;

import com.g123.sfems.module.catalog.base.dto.CatalogInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;

/** Payload sửa môn học. Không gửi {@code educationLevels} là để nguyên, gửi lên (kể cả rỗng) là thay cả danh sách. */
public record SubjectPatchRequest(
        // Mã môn luôn bằng mã môn dạy học nên phải là hai chữ số.
        @Pattern(regexp = "^\\d{2}$", message = "Mã môn gồm đúng hai chữ số")
        String code,
        @Size(min = 1, message = "Vui lòng nhập tên")
        @Text(value = FieldRule.NAME, label = "Tên")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        @Pattern(regexp = "^\\d{2}$", message = "Mã môn dạy học gồm đúng hai chữ số")
        String teachingCode,
        @Valid
        List<SubjectLevelInput> educationLevels) implements CatalogInput {
}
