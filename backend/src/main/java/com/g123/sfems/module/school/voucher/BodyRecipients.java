package com.g123.sfems.module.school.voucher;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Tìm người nhận thông báo ở cơ quan quản lý, theo mã quyền chứ không theo tên vai trò. */
@Component
public class BodyRecipients {

    private final JdbcTemplate jdbc;

    public BodyRecipients(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Các tài khoản đang hoạt động của cơ quan {@code bodyId} có quyền {@code permission}. */
    public List<Long> holding(String permission, Long bodyId) {
        if (bodyId == null) {
            return List.of();
        }
        return jdbc.queryForList("""
                SELECT DISTINCT u.id FROM users u
                JOIN user_sos us ON us.id = u.id
                JOIN user_roles ur ON ur.user_id = u.id
                JOIN role_permissions rp ON rp.role_id = ur.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE p.code = ? AND u.status = 'ACTIVE' AND us.managing_body_id = ?
                """, Long.class, permission, bodyId);
    }

    /** Cơ quan quản lý của trường, null khi trường chưa gán. */
    public Long bodyOfSchool(Long schoolId) {
        if (schoolId == null) {
            return null;
        }
        return jdbc.queryForList("SELECT department_of_education_id FROM schools WHERE id = ?", Long.class, schoolId)
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
}
