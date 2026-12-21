package com.g123.sfems.module.organization.school.service;

import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Các trường người đang đăng nhập được thấy: quản trị viên và Sở thấy mọi trường, UBND thấy trường mình quản lý,
 * tài khoản trường thấy đúng trường mình.
 * Dùng cho báo cáo và truy vấn SQL thuần không qua phạm vi dòng. Quy tắc phải khớp với chính sách phân quyền dòng của
 * các vai trò, nếu không báo cáo sẽ lệch với màn danh sách.
 */
@Component
public class VisibleSchools {

    private final RowLevelPrincipalResolver principals;
    private final ManagedSchoolsCache managedSchools;

    public VisibleSchools(RowLevelPrincipalResolver principals, ManagedSchoolsCache managedSchools) {
        this.principals = principals;
        this.managedSchools = managedSchools;
    }

    /** Tập id trường, {@code null} là mọi trường. */
    public Set<Long> current() {
        RowLevelPrincipal principal = principals.current().orElse(null);
        if (principal == null) {
            return Set.of();
        }
        if (principal.roleCodes().contains("ADMIN") || isCityBody(principal.managingBodyId())) {
            return null;
        }
        if (principal.managingBodyId() != null) {
            return managedSchools.schoolsOf(principal.managingBodyId());
        }
        return principal.schoolId() == null ? Set.of() : Set.of(principal.schoolId());
    }

    /** Cấp của người xem: {@code CITY}, {@code BODY}, {@code SCHOOL} hoặc {@code NONE}. */
    public String level() {
        RowLevelPrincipal principal = principals.current().orElse(null);
        if (principal == null) {
            return "NONE";
        }
        if (principal.roleCodes().contains("ADMIN") || isCityBody(principal.managingBodyId())) {
            return "CITY";
        }
        if (principal.managingBodyId() != null) {
            return "BODY";
        }
        return principal.schoolId() == null ? "NONE" : "SCHOOL";
    }

    /**
     * Mệnh đề SQL lọc theo tập trường trên cột {@code column}, {@code FALSE} khi không thấy trường nào. Chỉ ghép id số.
     * Luôn có khoảng trắng hai đầu để không dính vào phần SQL trước và sau.
     */
    public String sqlFilter(String column) {
        Set<Long> ids = current();
        if (ids == null) {
            return " ";
        }
        if (ids.isEmpty()) {
            return " AND FALSE ";
        }
        return " AND " + column + " IN (" + ids.stream().map(String::valueOf).collect(Collectors.joining(","))
                + ") ";
    }

    /** Cơ quan này có phải Sở không, đọc từ cache. */
    public boolean isCityBody(Long bodyId) {
        return managedSchools.isCityBody(bodyId);
    }
}
