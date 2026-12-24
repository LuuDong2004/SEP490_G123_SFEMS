package com.g123.sfems.module.school.base;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.base.SchoolOwnedEntity;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Phân quyền dòng chung cho dữ liệu thuộc trường, lớp con chỉ khai tên resource và kiểu entity.
 * Mặc định {@code NONE}: vai trò chưa được gán phạm vi thì không thấy gì.
 */
public abstract class SchoolOwnedPolicies<T extends SchoolOwnedEntity> implements RowLevelPolicySet<T> {

    @Override
    public DefaultScope defaultScope() {
        return DefaultScope.NONE;
    }

    /** {@code school.id} là cột giới hạn phạm vi theo trường. */
    @Override
    public List<FieldDescriptor> fields() {
        return List.of(
                FieldDescriptor.id("id"),
                FieldDescriptor.reference("school", School.class),
                FieldDescriptor.column("active", Boolean.class, false),
                FieldDescriptor.column("createdAt", Instant.class, false));
    }

    @Override
    public Set<String> notCheckSafe() {
        return Set.of("id", "createdAt", "updatedAt");
    }
}
