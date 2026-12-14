package com.g123.sfems.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Gán tạm mật khẩu biết trước cho một tài khoản có sẵn để test đăng nhập thật, rồi trả lại đúng mã băm cũ. */
public final class TempPassword implements AutoCloseable {

    public static final String VALUE = TempAccount.PASSWORD;

    private final JdbcTemplate jdbc;
    private final long userId;
    private final String oldHash;

    private TempPassword(JdbcTemplate jdbc, long userId, String oldHash) {
        this.jdbc = jdbc;
        this.userId = userId;
        this.oldHash = oldHash;
    }

    public static TempPassword set(JdbcTemplate jdbc, PasswordEncoder encoder, String username) {
        Long id = jdbc.queryForObject("select id from users where username = ?", Long.class, username);
        String old = jdbc.queryForObject("select password_hash from users where id = ?", String.class, id);
        // Ghi thẳng cột, vì đổi mật khẩu qua service sẽ kết thúc phiên và ghi lịch sử của tài khoản.
        jdbc.update("update users set password_hash = ? where id = ?", encoder.encode(VALUE), id);
        return new TempPassword(jdbc, id, old);
    }

    @Override
    public void close() {
        // Xoá cả bộ đếm sai mật khẩu để không để lại khoá trên tài khoản dùng chung.
        jdbc.update("update users set password_hash = ?, failed_login_count = 0, login_locked_until = null where id = ?",
                oldHash, userId);
    }
}
