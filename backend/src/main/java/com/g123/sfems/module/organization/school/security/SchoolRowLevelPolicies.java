package com.g123.sfems.module.organization.school.security;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.catalog.ward.Ward;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.OrgStatus;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import com.g123.sfems.shared.security.rowlevel.FieldDescriptor;
import com.g123.sfems.shared.security.rowlevel.RowLevelPolicySet;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Các trường dữ liệu dùng được trong chính sách phân quyền dòng của {@code schools}.
 * Chính sách ở đây chỉ lọc danh sách trường, không lan sang bảng khác. Mỗi bảng nghiệp vụ cần chính sách riêng.
 */
@Component
public class SchoolRowLevelPolicies implements RowLevelPolicySet<School> {

    @Override
    public String resource() {
        return "schools";
    }

    @Override
    public Class<School> entityClass() {
        return School.class;
    }

    /**
     * Vai trò chưa có chính sách thì không thấy gì. Để {@code FULL} thì quên khai chính sách sẽ lộ dữ liệu trường khác.
     */
    @Override
    public DefaultScope defaultScope() {
        return DefaultScope.NONE;
    }

    /**
     * Không đưa mã, tên, địa chỉ vào đây vì là chữ tự do, sửa một lỗi chính tả là phạm vi sai. {@code wardText} có mặt vì
     * {@code CompilerAgreementTest} cần một cột thường cho phép rỗng.
     */
    @Override
    public List<FieldDescriptor> fields() {
        return List.of(
                FieldDescriptor.id("id"),
                FieldDescriptor.column("status", OrgStatus.class, false),
                FieldDescriptor.reference("ward", Ward.class),
                FieldDescriptor.column("wardText", String.class),
                FieldDescriptor.column("createdAt", Instant.class, false),
                FieldDescriptor.reference("departmentOfEducation", DepartmentOfEducation.class),
                FieldDescriptor.reference("educationLevel", EducationLevel.class));
    }

    /** Trường chỉ có giá trị sau khi lưu nên không kiểm được trên bản ghi vừa tạo. */
    @Override
    public Set<String> notCheckSafe() {
        return Set.of("id", "createdAt", "updatedAt");
    }
}
