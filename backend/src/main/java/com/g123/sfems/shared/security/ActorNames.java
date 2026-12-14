package com.g123.sfems.shared.security;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Tên hiển thị của người đang thao tác, ghi kèm id vào các nhật ký để vẫn đọc được khi tài khoản đã bị xoá. */
@Component
public class ActorNames {

    private final JdbcTemplate jdbc;

    public ActorNames(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String current() {
        return CurrentUser.id().map(this::of).orElse(null);
    }

    public String of(Long userId) {
        if (userId == null) {
            return null;
        }
        List<String> names = jdbc.queryForList(
                "SELECT COALESCE(NULLIF(full_name, ''), username) FROM users WHERE id = ?", String.class, userId);
        return names.isEmpty() ? null : names.get(0);
    }
}
