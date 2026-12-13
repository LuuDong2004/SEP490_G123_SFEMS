package com.g123.sfems.support;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserStatus;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.user.repo.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Tài khoản quản trị tạm cho test phải sai mật khẩu, khoá tạm, đổi mật khẩu — không đụng tài khoản thử dùng chung
 * trên CSDL thật. {@link #drop()} xoá nó cùng các dòng trỏ tới nó (phiên, nhật ký đăng nhập).
 */
public final class TempAccount {

    public static final String PASSWORD = "Kiem@Thu#Tam9x";

    public final long id;
    public final String username;
    private final JdbcTemplate jdbc;

    private TempAccount(long id, String username, JdbcTemplate jdbc) {
        this.id = id;
        this.username = username;
        this.jdbc = jdbc;
    }

    public static TempAccount create(UserRepository users, PasswordEncoder encoder, JdbcTemplate jdbc) {
        String username = "tmp.r5." + UUID.randomUUID().toString().substring(0, 8);
        User user = users.saveAndFlush(User.create(UserType.SYSTEM, username, username + "@example.invalid",
                encoder.encode(PASSWORD), "Tài khoản thử tạm", UserStatus.ACTIVE, null, null));
        return new TempAccount(user.getId(), username, jdbc);
    }

    public void drop() {
        List<Map<String, Object>> refs = jdbc.queryForList("""
                SELECT cl.relname AS tbl, att.attname AS col
                FROM pg_constraint c
                JOIN pg_class cl ON cl.oid = c.conrelid
                JOIN pg_attribute att ON att.attrelid = c.conrelid AND att.attnum = ANY (c.conkey)
                WHERE c.contype = 'f' AND c.confrelid = 'users'::regclass""");
        for (Map<String, Object> ref : refs) {
            String table = (String) ref.get("tbl");
            if (!table.startsWith("user_")) {
                jdbc.update("DELETE FROM " + table + " WHERE " + ref.get("col") + " = ?", id);
            }
        }
        for (Map<String, Object> ref : refs) {
            String table = (String) ref.get("tbl");
            if (table.startsWith("user_")) {
                jdbc.update("DELETE FROM " + table + " WHERE " + ref.get("col") + " = ?", id);
            }
        }
        jdbc.update("DELETE FROM users WHERE id = ?", id);
    }
}
