package com.g123.sfems.module.security.rowlevel.api.dto;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.domain.security.user.User;
import java.time.Instant;
import tools.jackson.databind.JsonNode;

/**
 * Chính sách phạm vi dòng trả về giao diện.
 *
 * @param scope         cây điều kiện dạng JSON, giao diện sửa trực tiếp trên cây
 * @param invalidReason lý do hệ thống tự tắt chính sách, null nếu không bị tắt
 * @param source        luôn là {@code runtime}. Chính sách trong mã nguồn xem ở {@code /metadata}
 */
public record RowLevelPolicyResponse(
        Long id,
        String kind,
        RoleSummary role,
        String resource,
        String action,
        String name,
        String policyGroup,
        String description,
        JsonNode scope,
        /** Điều kiện sau khi ghi. null là dùng lại {@code scope}, giữ null để giao diện phân biệt với khai riêng mà giống nhau. */
        JsonNode checkScope,
        boolean enabled,
        String invalidReason,
        String source,
        UserSummary createdBy,
        UserSummary updatedBy,
        Instant createdAt,
        Instant updatedAt) {

    /** Vai rút gọn. */
    public record RoleSummary(Long id, String code, String name) {

        static RoleSummary from(Role role) {
            return new RoleSummary(role.getId(), role.getCode(), role.getName());
        }
    }

    /** Người tạo, người sửa. Null khi tài khoản đó đã bị xoá. */
    public record UserSummary(Long id, String username, String fullName) {

        static UserSummary from(User user) {
            return new UserSummary(user.getId(), user.getUsername(), user.getFullName());
        }
    }

    public static RowLevelPolicyResponse from(RowLevelPolicy policy, JsonNode scope, JsonNode checkScope) {
        return new RowLevelPolicyResponse(
                policy.getId(),
                policy.getKind().name(),
                policy.getRole() == null ? null : RoleSummary.from(policy.getRole()),
                policy.getResource(),
                policy.getAction(),
                policy.getName(),
                policy.getPolicyGroup(),
                policy.getDescription(),
                scope,
                checkScope,
                policy.isEnabled(),
                policy.getInvalidReason(),
                "runtime",
                policy.getCreatedBy() == null ? null : UserSummary.from(policy.getCreatedBy()),
                policy.getUpdatedBy() == null ? null : UserSummary.from(policy.getUpdatedBy()),
                policy.getCreatedAt(),
                policy.getUpdatedAt());
    }
}
