package com.g123.sfems.module.school.team;

import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.school.base.SchoolOwnedInput;
import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Num;
import com.g123.sfems.shared.validation.NumberRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body sửa tổ bộ môn. Ô null là giữ nguyên, bỏ tổ trưởng thì gửi {@code {"id": null}}.
 * {@code subjects} và {@code members} có gửi thì thay toàn bộ danh sách.
 */
public record SubjectTeamPatchRequest(
        @Size(min = 1, message = "Vui lòng nhập mã tổ")
        @Text(value = FieldRule.CODE, label = "Mã tổ")
        String code,
        @Size(min = 1, message = "Vui lòng nhập tên tổ")
        @Text(value = FieldRule.NAME, label = "Tên tổ")
        String name,
        @Num(value = NumberRule.COUNT, label = "Thứ tự") Integer sortOrder,
        Boolean active,
        @Text(value = FieldRule.NOTE, label = "Ghi chú")
        String note,
        IdRef school,
        IdRef leader,
        List<IdRef> subjects,
        List<IdRef> members) implements SchoolOwnedInput {
}
