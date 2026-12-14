package com.g123.sfems.module.catalog.subject;

import com.g123.sfems.domain.catalog.subject.Subject;
import com.g123.sfems.domain.catalog.subject.SubjectType;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Phản hồi của một môn học. {@code educationLevels} cùng dạng với {@link SubjectLevelInput} để màn sửa gửi lại được ngay.
 */
public record SubjectResponse(
        Long id,
        String code,
        String name,
        Integer sortOrder,
        Boolean active,
        String note,
        String teachingCode,
        List<Level> educationLevels,
        Instant createdAt,
        Instant updatedAt,
        @JsonProperty("_can") Map<String, Boolean> can) {

    public record Level(LevelSummary educationLevel, SubjectType subjectType, Integer sortOrder) {
    }

    /** Cấp học rút gọn. */
    public record LevelSummary(Long id, String code, String name) {
    }

    public static SubjectResponse from(Subject item, RowLevelSecurity rowLevel) {
        List<Level> levels = item.getEducationLevels().stream()
                .map(l -> new Level(
                        new LevelSummary(
                                l.getEducationLevel().getId(),
                                l.getEducationLevel().getCode(),
                                l.getEducationLevel().getName()),
                        l.getSubjectType(),
                        l.getSortOrder()))
                .toList();
        return new SubjectResponse(
                item.getId(), item.getCode(), item.getName(), item.getSortOrder(),
                item.getActive(), item.getNote(), item.getTeachingCode(), levels,
                item.getCreatedAt(), item.getUpdatedAt(),
                rowLevel == null ? Map.of() : rowLevel.capabilities(item));
    }
}
