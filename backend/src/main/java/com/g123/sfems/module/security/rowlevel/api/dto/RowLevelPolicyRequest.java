package com.g123.sfems.module.security.rowlevel.api.dto;

import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Body tạo chính sách phạm vi dòng. Ở đây chỉ kiểm hình dạng, nội dung điều kiện do {@code PolicyCompiler} kiểm khi lưu và
 * trả 422 chỉ đúng nút sai.
 *
 * @param scope cây điều kiện dạng JSON thô, để lỗi là câu của trình biên dịch chứ không phải lỗi đọc JSON
 */
public record RowLevelPolicyRequest(
        @NotBlank(message = "Vui lòng chọn loại phạm vi") String kind,
        RoleRef role,
        @NotBlank(message = "Vui lòng chọn chức năng áp dụng") @Size(max = 64) String resource,
        @NotBlank(message = "Vui lòng chọn thao tác") @Size(max = 16) String action,
        @NotBlank(message = "Vui lòng nhập tên") @Text(value = FieldRule.NAME, label = "Tên", max = 160) String name,
        @Text(value = FieldRule.SHORT_TEXT, label = "Nhóm", max = 64) String policyGroup,
        @Text(value = FieldRule.NOTE, label = "Mô tả") String description,
        @NotNull(message = "Chưa khai điều kiện") JsonNode scope,
        /**
         * Điều kiện dòng phải thoả sau khi lưu, chỉ dùng cho chính sách {@code write}. Không khai thì dùng lại {@code scope},
         * nhờ vậy người sửa không đẩy được dòng ra ngoài phạm vi của mình. Khai riêng khi điều kiện theo trạng thái, ví dụ
         * được sửa bản nháp và được chuyển nó sang trạng thái khác.
         */
        JsonNode checkScope,
        Boolean enabled) {

    /** Jackson đọc ô JSON {@code null} thành {@code NullNode}. Đưa về null để không bị hiểu là cây rỗng, tức thấy hết. */
    public RowLevelPolicyRequest {
        scope = scope == null || scope.isNull() ? null : scope;
        checkScope = checkScope == null || checkScope.isNull() ? null : checkScope;
    }
}
