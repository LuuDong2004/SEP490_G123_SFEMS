package com.g123.sfems.module.catalog.educationlevel.api.dto;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.Map;

/** Phản hồi của một cấp học. */
public record EducationLevelResponse(
        Long id,
        String code,
        String name,
        String shortName,
        Integer sortOrder,
        Boolean active,
        String note,
        Instant createdAt,
        Instant updatedAt,
        /**
         * Người gọi được làm gì với dòng này. Luôn rỗng vì cấp học không phân quyền theo dòng, giữ để cùng dạng với API khác.
         */
        @JsonProperty("_can")
        Map<String, Boolean> can) {

    /** Không kèm quyền trên dòng, dùng khi trả lại bản ghi vừa xoá. */
    public static EducationLevelResponse from(EducationLevel level) {
        return from(level, null);
    }

    public static EducationLevelResponse from(EducationLevel level, RowLevelSecurity rowLevel) {
        return new EducationLevelResponse(
                level.getId(),
                level.getCode(),
                level.getName(),
                level.getShortName(),
                level.getSortOrder(),
                level.getActive(),
                level.getNote(),
                level.getCreatedAt(),
                level.getUpdatedAt(),
                rowLevel == null ? Map.of() : rowLevel.capabilities(level));
    }
}
