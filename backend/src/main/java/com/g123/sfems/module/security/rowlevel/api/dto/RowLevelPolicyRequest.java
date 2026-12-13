package com.g123.sfems.module.security.rowlevel.api.dto;

import com.g123.sfems.shared.validation.FieldRule;
import com.g123.sfems.shared.validation.Text;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * A new policy.
 *
 * <p>Bean validation covers only the shape. Everything that makes a policy
 * <em>meaningful</em> — the resource being managed, the fields existing, the
 * operators suiting their types, the literals coercing, the context keys being
 * registered — is checked by {@code PolicyCompiler} when the service saves it,
 * and refused with a {@code 422} pointing at the offending node. That is the one
 * place a broken policy is stopped outright, because it is the only place
 * somebody is present to fix it.
 *
 * @param scope the condition tree, as JSON. Taken as a raw node rather than a
 *              typed object so that a malformed tree produces the compiler's
 *              message about which node is wrong, instead of a deserialisation
 *              error about a field nobody wrote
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
         * The {@code WITH CHECK} clause, for a {@code write} policy: what the row
         * may look like <em>after</em> the save.
         *
         * <p>Null means "the same as {@code scope}", which is Postgres's default
         * and the safe one — the same condition on both sides is what stops a
         * row being pushed out of its writer's own sight. Send one explicitly
         * when the condition is about workflow state rather than ownership:
         * "you may edit drafts" must not also mean "and never publish one".
         *
         * <p>Ignored for {@code read} and {@code delete}, which leave no new
         * state to check.
         */
        JsonNode checkScope,
        Boolean enabled) {
}
