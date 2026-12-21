package com.g123.sfems.module.school.procurement;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.JwtService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Hai lãnh đạo Sở cùng lúc duyệt và trả lại một kế hoạch: người sau phải chờ người trước ghi xong rồi thấy kế hoạch đã
 * duyệt, không được đưa kế hoạch về Nháp khi các đề xuất đã hoàn tất. Hai giao dịch chạy song song trên CSDL thật nên không
 * dùng @Transactional của test, dữ liệu thử (năm ngân sách 2097) được dọn sau mỗi lần chạy.
 */
@SpringBootTest
class ProcurementPlanLockTest {

    static final int YEAR = 2097;

    @Autowired
    ProcurementPlanService plans;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    JwtService jwt;

    @Autowired
    JwtDecoder decoder;

    @Autowired
    UserRepository users;

    long leaderId;
    long plan;
    long proposal;

    @BeforeEach
    void setUp() {
        List<Map<String, Object>> found = jdbc.queryForList("""
                SELECT u.id, u.username, us.managing_body_id FROM users u JOIN user_sos us ON us.id = u.id
                WHERE u.status = 'ACTIVE' AND EXISTS (SELECT 1 FROM user_roles ur
                      JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id
                      WHERE ur.user_id = u.id AND p.code = 'procurement_plans:approve')
                ORDER BY (u.username = 'so.lanhdao') DESC, u.id LIMIT 1""");
        List<Long> schools = jdbc.queryForList("SELECT id FROM schools ORDER BY id LIMIT 1", Long.class);
        List<Long> catalogs = jdbc.queryForList("SELECT id FROM equipment_catalogs ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!found.isEmpty() && !schools.isEmpty() && !catalogs.isEmpty(), "Thiếu dữ liệu nền");
        leaderId = ((Number) found.get(0).get("id")).longValue();
        long body = ((Number) found.get(0).get("managing_body_id")).longValue();
        // Người lập cũng là người duyệt để không sinh thông báo phải dọn.
        plan = jdbc.queryForObject("""
                INSERT INTO procurement_plans (managing_body_id, code, plan_date, title, budget_year, status, created_by_id,
                created_at) VALUES (?, ?, CURRENT_DATE, 'Thử khoá kế hoạch', ?, 'PENDING', ?, now()) RETURNING id""",
                Long.class, body, "THU-KHOA-" + System.nanoTime(), YEAR, leaderId);
        proposal = jdbc.queryForObject("""
                INSERT INTO purchase_proposals (school_id, proposal_date, budget_year, status, plan_id, created_by_id,
                created_at) VALUES (?, CURRENT_DATE, ?, 'APPROVED', ?, ?, now()) RETURNING id""", Long.class,
                schools.get(0), YEAR, plan, leaderId);
        jdbc.update("""
                INSERT INTO purchase_proposal_lines (proposal_id, line_no, catalog_id, name, quantity, planned_quantity,
                unit_price) VALUES (?, 1, ?, 'Thử', 2, 2, ?)""", proposal, catalogs.get(0), new BigDecimal("100"));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbc.update("DELETE FROM voucher_events WHERE (resource = 'procurement_plans' AND voucher_id = ?)"
                + " OR (resource = 'purchase_proposals' AND voucher_id = ?)", plan, proposal);
        jdbc.update("DELETE FROM notifications WHERE link IN (?, ?)", "/procurement-plans/show/" + plan,
                "/purchase-proposals/show/" + proposal);
        jdbc.update("DELETE FROM purchase_proposal_lines WHERE proposal_id = ?", proposal);
        jdbc.update("DELETE FROM purchase_proposals WHERE id = ?", proposal);
        jdbc.update("DELETE FROM procurement_plans WHERE id = ?", plan);
    }

    @Test
    @DisplayName("Đang duyệt thì người khác bấm Trả lại → chờ rồi báo kế hoạch không ở trạng thái chờ duyệt, kế hoạch giữ Đã duyệt")
    void returnWhileApprovingWaitsAndIsRefused() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        CountDownLatch approved = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> tx.executeWithoutResult(status -> asLeader(() -> {
                plans.approve(plan, null);
                approved.countDown();
                // Giữ giao dịch để người thứ hai đọc kế hoạch trước khi người thứ nhất ghi xong.
                sleep(1500);
            })));
            assertThat(approved.await(30, TimeUnit.SECONDS)).isTrue();
            Future<RuntimeException> second = pool.submit(() -> {
                try {
                    asLeader(() -> plans.returnToDraft(plan, "Trả lại thử khi đang duyệt"));
                    return null;
                } catch (RuntimeException e) {
                    return e;
                }
            });
            first.get(30, TimeUnit.SECONDS);
            assertThat(second.get(30, TimeUnit.SECONDS)).isInstanceOf(FieldValidationException.class)
                    .hasMessage("Kế hoạch không ở trạng thái chờ duyệt");
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT status FROM procurement_plans WHERE id = ?", String.class, plan))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("SELECT status FROM purchase_proposals WHERE id = ?", String.class, proposal))
                .isEqualTo("COMPLETED");
    }

    /** Chạy việc dưới tên lãnh đạo Sở trên luồng hiện tại. */
    private void asLeader(Runnable work) {
        User user = users.findById(leaderId).orElseThrow();
        String token = jwt.issueAccessToken(user, Instant.now(), null);
        List<SimpleGrantedAuthority> granted = jdbc.queryForList("SELECT DISTINCT p.code FROM user_roles ur"
                + " JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id"
                + " WHERE ur.user_id = ?", String.class, leaderId).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(decoder.decode(token), granted));
        try {
            work.run();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
