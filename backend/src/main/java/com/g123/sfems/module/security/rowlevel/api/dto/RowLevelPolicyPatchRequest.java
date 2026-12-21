package com.g123.sfems.module.security.rowlevel.api.dto;

import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Body sửa chính sách. Ô null là giữ nguyên, trừ {@code checkScope}.
 * Không cho đổi {@code kind} và {@code resource} vì như vậy là một chính sách khác. Cần thì xoá và tạo mới để nhật ký đúng.
 */
public record RowLevelPolicyPatchRequest(
        RoleRef role,
        @Size(max = 16) String action,
        @Text(value = FieldRule.NAME, label = "Tên", max = 160) String name,
        @Text(value = FieldRule.SHORT_TEXT, label = "Nhóm", max = 64) String policyGroup,
        @Text(value = FieldRule.NOTE, label = "Mô tả") String description,
        JsonNode scope,
        /**
         * Điều kiện dòng phải thoả sau khi lưu, chỉ dùng cho chính sách {@code write}. Chưa khai riêng thì dùng lại
         * {@code scope}, nhờ vậy người sửa không đẩy được dòng ra ngoài phạm vi của mình.
         * Không gửi là giữ nguyên, gửi {@code null} ({@code NullNode}) là bỏ điều kiện riêng.
         */
        JsonNode checkScope,
        Boolean enabled) {

    /** Jackson đọc ô JSON {@code null} thành {@code NullNode}. Đưa về null để không bị hiểu là cây rỗng, tức thấy hết. */
    public RowLevelPolicyPatchRequest {
        scope = scope == null || scope.isNull() ? null : scope;
    }
}
