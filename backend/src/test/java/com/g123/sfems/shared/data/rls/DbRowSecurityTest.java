package com.g123.sfems.shared.data.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.support.TestAccounts;
import java.time.Instant;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * RLS của PostgreSQL: câu SQL thuần không lọc trường vẫn chỉ thấy và ghi được dữ liệu trường của người gọi. Sở và các
 * job không có người dùng thì thấy hết.
 */
@SpringBootTest
class DbRowSecurityTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    long own;
    long other;
    String staff;
    String specialist;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        own = TestAccounts.school(jdbc);
        staff = TestAccounts.schoolStaff(jdbc);
        specialist = TestAccounts.soSpecialist(jdbc);
        // Một trường khác có thiết bị.
        Long found = jdbc.query("""
                SELECT e.school_id FROM equipment e WHERE e.school_id <> ?
                GROUP BY e.school_id ORDER BY count(*) DESC LIMIT 1""",
                rs -> rs.next() ? rs.getLong(1) : null, own);
        Assumptions.assumeTrue(found != null, "Không có trường thứ hai có tài sản");
        other = found;
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void schoolUserSeesOnlyOwnSchoolThroughNativeSql() {
        signIn(staff);
        assertThat(countEquipment(other)).isZero();
        assertThat(countEquipment(own)).isPositive();
        // Ngoài giao dịch cũng bị chặn.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM equipment WHERE school_id = ?", Long.class, other))
                .isZero();
        // Câu SQL nhắm vào trường khác vẫn không ra dòng nào.
        assertThat(inTx(() -> jdbc.queryForObject(
                "SELECT count(*) FROM rooms WHERE school_id <> ? AND school_id = ?", Long.class, own, other)))
                .isZero();
        assertThat(inTx(() -> jdbc.queryForObject("SELECT count(*) FROM inventory_sessions WHERE school_id <> ?",
                Long.class, own))).isZero();
        // Kết nối đã đổi sang vai thường, vì superuser thì RLS không áp dụng.
        assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isEqualTo(RowSecurityDataSource.APP_ROLE);
    }

    @Test
    void noTransferPartnersAnyMore() {
        // Không có trường đối tác nào nên phạm vi đọc chỉ là trường mình.
        signIn(staff);
        assertThat(inTx(() -> jdbc.queryForObject("SELECT cardinality(public.rls_linked_school_ids())",
                Integer.class))).isZero();
    }

    @Test
    void schoolUserCannotWriteAnotherSchool() {
        signIn(staff);
        // Sửa dòng của trường khác thì không thấy dòng nào để sửa.
        assertThat(rolledBack(() -> jdbc.update("UPDATE equipment SET note = note WHERE school_id = ?", other)))
                .isZero();
        assertThat(rolledBack(() -> jdbc.update("DELETE FROM rooms WHERE school_id = ?", other))).isZero();
        // Chuyển dòng của mình sang trường khác thì bị WITH CHECK chặn.
        assertThatThrownBy(() -> rolledBack(() -> jdbc.update(
                "UPDATE campuses SET school_id = ? WHERE id = (SELECT min(id) FROM campuses WHERE school_id = ?)",
                other, own)))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("row-level security");
        // Thêm dòng cho trường khác cũng bị WITH CHECK chặn.
        assertThatThrownBy(() -> rolledBack(() -> jdbc.update(
                "INSERT INTO campuses (school_id, code, name, created_at) VALUES (?, 'RLS-TEST', 'RLS', now())",
                other)))
                .isInstanceOf(DataAccessException.class)
                .rootCause().hasMessageContaining("row-level security");
    }

    @Test
    void noUserContextSeesEverything() {
        assertThat(countEquipment(other)).isPositive();
        assertThat(jdbc.queryForObject("SELECT current_setting('app.rls_mode', true)", String.class))
                .isEqualTo("bypass");
    }

    @Test
    void soUserSeesEverySchool() {
        signIn(specialist);
        assertThat(countEquipment(other)).isPositive();
        assertThat(countEquipment(own)).isPositive();
    }

    @Test
    void adminSeesEverySchool() {
        // Quản trị viên xem được dữ liệu của mọi trường để hỗ trợ, phần ghi do cổng chặn.
        signIn("admin", "test-session");
        assertThat(countEquipment(own)).isPositive();
        assertThat(countEquipment(other)).isPositive();
    }

    @Test
    void contextDoesNotLeakBetweenCheckouts() {
        signIn(staff);
        assertThat(countEquipment(other)).isZero();
        SecurityContextHolder.clearContext();
        assertThat(countEquipment(other)).isPositive();
        assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isNotEqualTo(RowSecurityDataSource.APP_ROLE);
    }

    private long countEquipment(long schoolId) {
        return inTx(() -> jdbc.queryForObject("SELECT count(*) FROM equipment WHERE school_id = ?", Long.class,
                schoolId));
    }

    private <T> T inTx(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    private <T> T rolledBack(Supplier<T> work) {
        return tx.execute(status -> {
            status.setRollbackOnly();
            return work.get();
        });
    }

    private void signIn(String username) {
        signIn(username, null);
    }

    private void signIn(String username, String sessionId) {
        User user = users.findByUsernameOrEmail(username).orElse(null);
        Assumptions.assumeTrue(user != null, "Thiếu tài khoản " + username);
        String token = jwt.issueAccessToken(user, Instant.now(), sessionId);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token)));
    }
}
