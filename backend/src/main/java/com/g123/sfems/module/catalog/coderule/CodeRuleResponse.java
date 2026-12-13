package com.g123.sfems.module.catalog.coderule;

import com.g123.sfems.domain.catalog.coderule.CodeRule;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.Map;

/** Hình dạng trên đường truyền của một quy tắc; {@code nextCode} là mã sẽ cấp tiếp theo. */
public record CodeRuleResponse(
        Long id,
        String code,
        String name,
        Integer sortOrder,
        Boolean active,
        String note,
        String target,
        String prefix,
        String suffix,
        Integer numberLength,
        Long currentNumber,
        String nextCode,
        Instant createdAt,
        Instant updatedAt,
        @JsonProperty("_can") Map<String, Boolean> can) {

    /**
     * "Mã tiếp theo" tính như lúc cấp thật ({@link CodeGenerator#nextFree}): bỏ qua mã đã có trong danh mục. Bộ đếm
     * lùi sau mã đã có (mã nạp sẵn, mã gõ tay) thì "Đã cấp đến số" hiện số ngay trước mã tiếp theo — số máy sẽ nhảy
     * qua khi cấp — chứ không phải bộ đếm thô, để hai ô không nói ngược nhau.
     */
    public static CodeRuleResponse from(CodeRule item, RowLevelSecurity rowLevel, CodeGenerator generator) {
        long current = item.getCurrentNumber() == null ? 0L : item.getCurrentNumber();
        CodeGenerator.Next next = generator == null
                ? new CodeGenerator.Next(current + 1, item.format(current + 1))
                : generator.nextFree(item.getTarget(), item.getPrefix(), item.getSuffix(), item.getNumberLength(),
                        current);
        return new CodeRuleResponse(
                item.getId(), item.getCode(), item.getName(), item.getSortOrder(),
                item.getActive(), item.getNote(), item.getTarget(), item.getPrefix(),
                item.getSuffix(), item.getNumberLength(), next.number() - 1,
                next.code(), item.getCreatedAt(), item.getUpdatedAt(),
                rowLevel == null ? Map.of() : rowLevel.capabilities(item));
    }
}
