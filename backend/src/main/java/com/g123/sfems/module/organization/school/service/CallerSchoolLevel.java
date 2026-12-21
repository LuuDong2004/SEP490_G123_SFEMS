package com.g123.sfems.module.organization.school.service;

import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cấp học của trường mà người gọi thuộc về, dùng cho các danh mục chia theo cấp.
 * Trả {@code null} (không lọc) với Sở, UBND, quản trị viên và trường chưa khai cấp học.
 * Đọc bằng JDBC vì {@code SchoolService} phụ thuộc vào các service danh mục đang dùng lớp này.
 */
@Component
public class CallerSchoolLevel {

    private final VisibleSchools visibleSchools;
    private final JdbcTemplate jdbc;

    public CallerSchoolLevel(VisibleSchools visibleSchools, JdbcTemplate jdbc) {
        this.visibleSchools = visibleSchools;
        this.jdbc = jdbc;
    }

    public Long educationLevelId() {
        if (!"SCHOOL".equals(visibleSchools.level())) {
            return null;
        }
        Set<Long> visible = visibleSchools.current();
        if (visible == null || visible.size() != 1) {
            return null;
        }
        return jdbc.query("SELECT education_level_id FROM schools WHERE id = ?",
                rs -> rs.next() ? (Long) rs.getObject(1, Long.class) : null, visible.iterator().next());
    }

    /** Như {@link #educationLevelId()} nhưng trả mã cấp (TH, THCS, THPT). */
    public String educationLevelCode() {
        Long id = educationLevelId();
        if (id == null) {
            return null;
        }
        return jdbc.query("SELECT code FROM education_levels WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, id);
    }
}
