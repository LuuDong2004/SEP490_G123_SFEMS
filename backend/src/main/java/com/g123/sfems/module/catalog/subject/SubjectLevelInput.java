package com.g123.sfems.module.catalog.subject;

import com.g123.sfems.domain.catalog.subject.SubjectType;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;

/** Một cấp học có dạy môn này, kèm loại (bắt buộc hay tự chọn). */
public record SubjectLevelInput(
        @NotNull(message = "Vui lòng chọn cấp học")
        @Valid
        IdRef educationLevel,
        SubjectType subjectType,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder) {
}
