package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.JwtService;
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
 * Hai lãnh đạo Sở cùng lúc duyệt một đợt kiểm kê: người sau phải chờ người trước ghi xong rồi thấy đợt đã duyệt, đợt chỉ
 * được phát động và báo tới các trường một lần. Hai giao dịch chạy song song trên CSDL thật nên không dùng @Transactional
 * của test, đợt thử được dọn sau mỗi lần chạy.
 */
@SpringBootTest
class InventoryCampaignLockTest {

    @Autowired
    InventoryCampaignService campaigns;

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
    long campaign;
    String title;

    @BeforeEach
    void setUp() {
        List<Map<String, Object>> found = jdbc.queryForList("""
                SELECT u.id, us.managing_body_id FROM users u JOIN user_sos us ON us.id = u.id
                WHERE u.status = 'ACTIVE' AND EXISTS (SELECT 1 FROM user_roles ur
                      JOIN role_permissions rp ON rp.role_id = ur.role_id JOIN permissions p ON p.id = rp.permission_id
                      WHERE ur.user_id = u.id AND p.code = 'inventory_campaigns:approve')
                ORDER BY (u.username = 'so.lanhdao') DESC, u.id LIMIT 1""");
        Assumptions.assumeTrue(!found.isEmpty(), "Thiếu lãnh đạo Sở có quyền duyệt đợt kiểm kê");
        leaderId = ((Number) found.get(0).get("id")).longValue();
        long body = ((Number) found.get(0).get("managing_body_id")).longValue();
        title = "Thử khoá đợt kiểm kê " + System.nanoTime();
        // Người lập cũng là người duyệt nên không có thông báo cho người lập. Ngày ở năm 2097 để không trùng đợt thật.
        campaign = jdbc.queryForObject("""
                INSERT INTO inventory_campaigns (managing_body_id, title, cutoff_date, deadline, status, submitted_at,
                created_by_id, created_at) VALUES (?, ?, DATE '2097-03-15', DATE '2097-04-15', 'PENDING', now(), ?, now())
                RETURNING id""", Long.class, body, title, leaderId);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbc.update("DELETE FROM notifications WHERE title = ?", "Đợt kiểm kê mới: " + title);
        jdbc.update("DELETE FROM inventory_campaigns WHERE id = ?", campaign);
    }

    @Test
    @DisplayName("Hai người cùng bấm Duyệt → người sau chờ rồi báo đợt không ở trạng thái chờ duyệt, mỗi trường chỉ nhận một thông báo")
    void secondApproverWaitsAndIsRefused() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        CountDownLatch approved = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> tx.executeWithoutResult(status -> asLeader(() -> {
                campaigns.approve(campaign, null);
                approved.countDown();
                // Giữ giao dịch để người thứ hai đọc đợt trước khi người thứ nhất ghi xong.
                sleep(1500);
            })));
            assertThat(approved.await(30, TimeUnit.SECONDS)).isTrue();
            Future<RuntimeException> second = pool.submit(() -> {
                try {
                    asLeader(() -> campaigns.approve(campaign, null));
                    return null;
                } catch (RuntimeException e) {
                    return e;
                }
            });
            first.get(30, TimeUnit.SECONDS);
            assertThat(second.get(30, TimeUnit.SECONDS)).isInstanceOf(FieldValidationException.class)
                    .hasMessage("Đợt kiểm kê không ở trạng thái chờ duyệt");
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT status FROM inventory_campaigns WHERE id = ?", String.class, campaign))
                .isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) - COUNT(DISTINCT recipient_id) FROM notifications WHERE title = ?",
                Integer.class, "Đợt kiểm kê mới: " + title)).isZero();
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
