package com.g123.sfems.support;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Công cụ cho đợt kiểm thử hệ thống (Báo cáo 5): gán một mật khẩu thử sinh ngẫu nhiên cho các tài khoản dùng khi
 * chạy ca trên giao diện, và trả lại mã băm cũ khi xong. Không phải ca kiểm thử (gắn tag tool).
 *
 * <pre>
 * R5_ACCOUNTS=set     R5_DIR=&lt;thư mục&gt; ./gradlew test --tests '*R5AccountSetup'
 * R5_ACCOUNTS=restore R5_DIR=&lt;thư mục&gt; ./gradlew test --tests '*R5AccountSetup'
 * </pre>
 * Ghi mật khẩu thử vào R5_DIR/matkhau.txt, mã băm cũ vào R5_DIR/goc.tsv để trả lại.
 */
@Tag("tool")
@SpringBootTest
class R5AccountSetup {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder encoder;

    @Test
    void run() throws Exception {
        String mode = System.getenv("R5_ACCOUNTS");
        String dir = System.getenv("R5_DIR");
        Assumptions.assumeTrue(mode != null && dir != null, "đặt R5_ACCOUNTS và R5_DIR");
        Path base = Path.of(dir);
        Files.createDirectories(base);
        if ("set".equals(mode)) {
            set(base);
        } else if ("restore".equals(mode)) {
            restore(base);
        }
    }

    private void set(Path base) throws Exception {
        Path saved = base.resolve("goc.tsv");
        if (Files.exists(saved)) {
            throw new IllegalStateException("goc.tsv đã có: chạy restore trước, không ghi đè mã băm gốc");
        }
        List<String> names = accounts();
        String password = randomPassword();
        List<String> lines = new ArrayList<>();
        for (String name : names) {
            Map<String, Object> row = jdbc.queryForMap(
                    "select id, password_hash, mfa_email from users where username = ?", name);
            lines.add(row.get("id") + "\t" + row.get("password_hash") + "\t" + row.get("mfa_email"));
        }
        Files.write(saved, lines, StandardCharsets.UTF_8);
        String hash = encoder.encode(password);
        for (String name : names) {
            jdbc.update("update users set password_hash = ?, failed_login_count = 0, login_locked_until = null "
                    + "where username = ?", hash, name);
        }
        Files.writeString(base.resolve("matkhau.txt"), password + System.lineSeparator()
                + String.join(System.lineSeparator(), names) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private void restore(Path base) throws Exception {
        Path saved = base.resolve("goc.tsv");
        for (String line : Files.readAllLines(saved, StandardCharsets.UTF_8)) {
            String[] part = line.split("\t");
            jdbc.update("update users set password_hash = ?, mfa_email = ?, failed_login_count = 0, "
                    + "login_locked_until = null where id = ?", part[1], Boolean.parseBoolean(part[2]),
                    Long.parseLong(part[0]));
        }
        Files.delete(saved);
        Files.deleteIfExists(base.resolve("matkhau.txt"));
    }

    /** Quản trị, hai tài khoản Sở, cán bộ thiết bị và hiệu trưởng của hai trường có dữ liệu. */
    private List<String> accounts() {
        List<String> names = new ArrayList<>();
        names.add("admin");
        names.add(TestAccounts.soLeader(jdbc));
        names.add(TestAccounts.soSpecialist(jdbc));
        names.addAll(jdbc.queryForList("""
                SELECT u.username FROM users u JOIN user_schools us ON us.id = u.id
                WHERE u.status = 'ACTIVE' AND (u.username LIKE '%.cbtb' OR u.username LIKE '%.hieutruong')
                  AND us.school_id IN (
                      SELECT e.school_id FROM equipment e GROUP BY e.school_id ORDER BY count(*) DESC LIMIT 2)
                ORDER BY u.username""", String.class));
        return names;
    }

    private static String randomPassword() {
        SecureRandom random = new SecureRandom();
        StringBuilder out = new StringBuilder("R5@");
        for (int i = 0; i < 14; i++) {
            out.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return out.append("#9").toString();
    }
}
