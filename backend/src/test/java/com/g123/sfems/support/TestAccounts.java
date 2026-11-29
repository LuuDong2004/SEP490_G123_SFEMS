package com.g123.sfems.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Assumptions;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Tài khoản thử cho test chạy trên CSDL thật — chọn theo VAI, không gắn cứng tên tài khoản demo.
 *
 * <p>Dữ liệu demo THCS ({@code thcs.*}, {@code so.*}) đã bị changelog 210 xoá, hệ thống chỉ còn cấp THPT: test nào còn
 * gõ thẳng tên cũ đều bị bỏ qua. Lớp này tìm tài khoản đang hoạt động theo mã vai, ưu tiên tên demo cũ nếu CSDL còn
 * giữ (bản dev cũ vẫn chạy như trước).
 *
 * <p>Trường thử: trường có cán bộ thiết bị quản lý cả trường (không ghim cơ sở), có lãnh đạo trường, có thiết bị. Cán
 * bộ và lãnh đạo luôn cùng trường đó. Gọi trước khi đặt người dùng vào ngữ cảnh (truy vấn không có người dùng thì RLS
 * cho thấy hết).
 *
 * <p>Mật khẩu không ghi trong mã: đặt biến môi trường {@code SFEMS_TEST_PASSWORD} (mật khẩu chung của tài khoản thử
 * trên máy mình). Không đặt thì thử mật khẩu demo của seed cũ.
 */
public final class TestAccounts {

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private TestAccounts() {
    }

    /** Cán bộ thiết bị của trường thử (vai SCHOOL_STAFF, không ghim cơ sở). */
    public static String schoolStaff(JdbcTemplate jdbc) {
        long school = school(jdbc);
        return CACHE.computeIfAbsent("staff", k -> pick(jdbc, "SCHOOL_STAFF", "thcs.canbo", school));
    }

    /** Lãnh đạo trường của trường thử (vai SCHOOL_LEADER, cùng trường với {@link #schoolStaff}). */
    public static String schoolLeader(JdbcTemplate jdbc) {
        long school = school(jdbc);
        return CACHE.computeIfAbsent("leader", k -> pick(jdbc, "SCHOOL_LEADER", "thcs.hieutruong", school));
    }

    /** Chuyên viên Sở (vai SO_SPECIALIST). */
    public static String soSpecialist(JdbcTemplate jdbc) {
        return CACHE.computeIfAbsent("soSpecialist", k -> pick(jdbc, "SO_SPECIALIST", "so.chuyenvien", null));
    }

    /** Lãnh đạo Sở (vai SO_LEADER). */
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

    /** Mật khẩu thử theo thứ tự: biến môi trường, rồi mật khẩu demo của seed cũ. */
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
