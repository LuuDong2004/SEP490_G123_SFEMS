package com.g123.sfems.module.school.procurement;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * NC-05: hai người lập kế hoạch mua sắm cùng lúc không nhận trùng mã KHMS. Hai giao dịch THẬT chạy song song trên CSDL
 * (không bọc @Transactional của test): người thứ nhất lấy mã, ghi kế hoạch rồi giữ giao dịch; người thứ hai lấy mã
 * trong lúc đó. Năm ngân sách 2098 không có dữ liệu thật; dọn sạch sau mỗi lần chạy.
 */
@SpringBootTest
class PlanCodeConcurrencyTest {

    static final int YEAR = 2098;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    long body;

    @BeforeEach
    void setUp() {
        Long found = jdbc.query("SELECT id FROM departments_of_education WHERE type = 'SO' ORDER BY id LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : null);
        Assumptions.assumeTrue(found != null, "Thiếu Sở GD&ĐT trong dữ liệu nền");
        body = found;
        cleanUp();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM procurement_plans WHERE budget_year = ? AND code LIKE ?", YEAR, "KHMS-" + YEAR + "-%");
    }

    @Test
    @DisplayName("Hai người lập kế hoạch cùng năm ngân sách cùng lúc → KHMS-2098-001 và KHMS-2098-002, không trùng")
    void concurrentCreatorsGetDistinctCodes() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        CountDownLatch firstHolds = new CountDownLatch(1);
        CountDownLatch secondAsks = new CountDownLatch(1);

        CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> tx.execute(status -> {
            String code = PlanCodes.next(jdbc, YEAR);
            jdbc.update("INSERT INTO procurement_plans (managing_body_id, title, budget_year, status, created_at, code,"
                    + " plan_date) VALUES (?, 'Kế hoạch thử lập song song', ?, 'DRAFT', now(), ?, ?)",
                    body, YEAR, code, LocalDate.now());
            firstHolds.countDown();
            await(secondAsks);
            // Giữ giao dịch thêm một lúc để người thứ hai chắc chắn hỏi mã trước khi người thứ nhất ghi xong.
            sleep(800);
            return code;
        }));
        assertThat(firstHolds.await(30, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<String> second = CompletableFuture.supplyAsync(() -> tx.execute(status -> {
            secondAsks.countDown();
            return PlanCodes.next(jdbc, YEAR);
        }));

        assertThat(first.get(30, TimeUnit.SECONDS)).isEqualTo("KHMS-" + YEAR + "-001");
        assertThat(second.get(30, TimeUnit.SECONDS)).isEqualTo("KHMS-" + YEAR + "-002");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
