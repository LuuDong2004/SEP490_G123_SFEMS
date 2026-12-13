package com.g123.sfems.module.system.dataimport;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.module.system.dataimport.OnboardingValidator.Result;
import com.g123.sfems.module.system.dataimport.OnboardingValidator.Staged;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trường đã khoá khai thiết bị ban đầu: tệp nhập vẫn ghi được phòng, cán bộ, lớp; dòng trang Thiết bị được bỏ qua kèm
 * lời giải thích (không chặn cả lô). Trường chưa khoá: dòng thiết bị kiểm như thường.
 */
@SpringBootTest
@Transactional
class OpeningBalanceImportTest {

    @Autowired
    OnboardingValidator validator;

    @Autowired
    JdbcTemplate jdbc;

    long school;

    @BeforeEach
    void pick() {
        List<Long> schools = jdbc.queryForList("SELECT id FROM schools ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!schools.isEmpty(), "Thiếu trường");
        school = schools.get(0);
        jdbc.update("DELETE FROM school_opening_balances WHERE school_id = ?", school);
    }

    @Test
    void lockedSchoolSkipsEquipmentRowsButKeepsTheRest() {
        jdbc.update("INSERT INTO school_opening_balances (school_id, closed_at, equipment_count) VALUES (?, now(), 0)",
                school);
        Map<Long, Result> results = validator.validate(school, rows());
        assertThat(results.get(1L).status()).isEqualTo(OnboardingValidator.SKIPPED);
        assertThat(results.get(1L).messages()).anySatisfy(m -> assertThat(m.text()).contains("khoá khai thiết bị"));
        assertThat(results.get(2L).status()).isNotEqualTo(OnboardingValidator.SKIPPED);
    }

    @Test
    void openSchoolStillChecksEquipmentRows() {
        Map<Long, Result> results = validator.validate(school, rows());
        assertThat(results.get(1L).status()).isNotEqualTo(OnboardingValidator.SKIPPED);
    }

    /**
     * D-005 (TS07-05, USA-04): dòng ghi Mã cũ mà số lượng lớn hơn 1 phải bị bắt ngay ở bước kiểm tra, đúng cột Mã cũ,
     * đúng nguyên nhân — không để lọt tới lúc ghi rồi báo "mã đã tồn tại".
     */
    @Test
    void legacyCodeWithSeveralCopiesFailsAtCheckOnLegacyColumn() {
        Map<Long, Result> results = validator.validate(school, List.of(new Staged(1L, OnboardingSheet.EQUIPMENT, 6,
                Map.of("legacy", "P1-OLD-03", "name", "Bàn thí nghiệm thử", "quantity", "3"), false)));
        Result row = results.get(1L);
        assertThat(row.status()).isEqualTo(OnboardingValidator.ERROR);
        assertThat(row.messages()).anySatisfy(m -> {
            assertThat(m.level()).isEqualTo("error");
            assertThat(m.field()).isEqualTo("legacy");
            assertThat(m.text()).contains("Mã cũ chỉ ghi được khi số lượng là 1");
        });
    }

    /** Cùng dòng nhưng số lượng 1 thì mã cũ hợp lệ. */
    @Test
    void legacyCodeWithOneCopyPasses() {
        Map<Long, Result> results = validator.validate(school, List.of(new Staged(1L, OnboardingSheet.EQUIPMENT, 6,
                Map.of("legacy", "P1-OLD-03-" + System.nanoTime(), "name", "Bàn thí nghiệm thử", "quantity", "1"), false)));
        assertThat(results.get(1L).messages()).noneSatisfy(m -> assertThat(m.field()).isEqualTo("legacy"));
    }

    private static List<Staged> rows() {
        return List.of(
                new Staged(1L, OnboardingSheet.EQUIPMENT, 2, Map.of("name", "Bàn thí nghiệm thử", "quantity", "1"), false),
                new Staged(2L, OnboardingSheet.STAFF, 2, Map.of("code", "THU01", "name", "Nguyễn Văn Thử"), false));
    }
}
