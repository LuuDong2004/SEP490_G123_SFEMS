package com.g123.sfems.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Assumptions;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tài khoản thử cho test chạy trên CSDL thật, chọn theo vai thay vì gắn cứng tên tài khoản.
 *
 * <p>Trường thử là trường có cán bộ thiết bị và lãnh đạo cùng quản lý cả trường, có thiết bị. Phải gọi trước khi đặt
 * người dùng vào ngữ cảnh, vì truy vấn không có người dùng thì RLS mới cho thấy hết.
 *
 * <p>Mật khẩu thử đặt ở biến môi trường {@code SFEMS_TEST_PASSWORD}, không đặt thì thử mật khẩu của dữ liệu seed.
 */
public final class TestAccounts {

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private TestAccounts() {
    }

    /** Cán bộ thiết bị của trường thử. */
    public static String schoolStaff(JdbcTemplate jdbc) {
        long school = school(jdbc);
        return CACHE.computeIfAbsent("staff", k -> pick(jdbc, "SCHOOL_STAFF", "thcs.canbo", school));
    }

    /** Lãnh đạo của trường thử, cùng trường với {@link #schoolStaff}. */
    public static String schoolLeader(JdbcTemplate jdbc) {
        long school = school(jdbc);
        return CACHE.computeIfAbsent("leader", k -> pick(jdbc, "SCHOOL_LEADER", "thcs.hieutruong", school));
    }

    public static String soSpecialist(JdbcTemplate jdbc) {
        return CACHE.computeIfAbsent("soSpecialist", k -> pick(jdbc, "SO_SPECIALIST", "so.chuyenvien", null));
    }

    public static String soLeader(JdbcTemplate jdbc) {
        return CACHE.computeIfAbsent("soLeader", k -> pick(jdbc, "SO_LEADER", "so.lanhdao", null));
    }

    /** Id trường thử. */
    public static long school(JdbcTemplate jdbc) {
        return Long.parseLong(CACHE.computeIfAbsent("school", k -> {
            List<Long> found = jdbc.queryForList("""
                    SELECT us.school_id FROM users u JOIN user_schools us ON us.id = u.id
                    JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id AND r.code = 'SCHOOL_STAFF'
                    JOIN schools s ON s.id = us.school_id AND s.status = 'ACTIVE'
                    WHERE u.status = 'ACTIVE' AND us.campus_id IS NULL
                      AND EXISTS (SELECT 1 FROM users l JOIN user_schools ls ON ls.id = l.id
                                  JOIN user_roles lr ON lr.user_id = l.id
                                  JOIN roles lro ON lro.id = lr.role_id AND lro.code = 'SCHOOL_LEADER'
                                  WHERE ls.school_id = us.school_id AND l.status = 'ACTIVE' AND ls.campus_id IS NULL)
                      AND EXISTS (SELECT 1 FROM equipment e WHERE e.school_id = us.school_id)
                    ORDER BY (u.username = 'thcs.canbo') DESC, u.id LIMIT 1""", Long.class);
            Assumptions.assumeTrue(!found.isEmpty(), "Thiếu trường có cán bộ thiết bị, lãnh đạo trường và thiết bị");
            return String.valueOf(found.get(0));
        }));
    }

    /** Các mật khẩu để thử lần lượt: biến môi trường trước, rồi mật khẩu của dữ liệu seed. */
    public static List<String> passwordCandidates() {
        List<String> list = new ArrayList<>();
        String env = System.getenv("SFEMS_TEST_PASSWORD");
        if (env != null && !env.isBlank()) {
            list.add(env.trim());
        }
        list.add("Demo@123");
        list.add("Admin@123");
        return list;
    }

    private static String pick(JdbcTemplate jdbc, String role, String legacy, Long school) {
        List<String> found = jdbc.queryForList("""
                SELECT u.username FROM users u JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id AND r.code = ?
                LEFT JOIN user_schools us ON us.id = u.id
                WHERE u.status = 'ACTIVE' AND (CAST(? AS bigint) IS NULL OR (us.school_id = ? AND us.campus_id IS NULL))
                ORDER BY (u.username = ?) DESC, u.id LIMIT 1""", String.class, role, school, school, legacy);
        Assumptions.assumeTrue(!found.isEmpty(), "Thiếu tài khoản vai " + role);
        return found.get(0);
    }
}
