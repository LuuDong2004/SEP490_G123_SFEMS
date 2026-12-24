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
 * Trường đã khoá khai thiết bị ban đầu thì tệp nhập vẫn ghi được phòng, cán bộ, lớp, dòng của trang Thiết bị bị bỏ qua
 * kèm lời giải thích. Trường chưa khoá thì dòng thiết bị kiểm như thường.
 */
@SpringBootTest
@Transactional
class OpeningBalanceImportTest {

    @Autowired
    OnboardingValidator validator;

    @Autowired
    EquipmentImport equipmentImport;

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

    /** 4294967297 vượt kiểu int (ép thẳng thành 1) nên vẫn phải bị chặn bởi giới hạn số cái một dòng. */
    @Test
    void quantityBeyondIntIsRejected() {
        Map<Long, Result> results = validator.validate(school, List.of(new Staged(1L, OnboardingSheet.EQUIPMENT, 6,
                Map.of("name", "Bàn thí nghiệm thử", "quantity", "4294967297"), false)));
        assertThat(results.get(1L).messages()).anySatisfy(m -> assertThat(m.text()).contains("Một dòng tối đa"));

        assertThat(equipmentImport.parse(Map.of("name", "Bàn thí nghiệm thử", "quantity", "4294967297"), school).errors())
                .anySatisfy(e -> assertThat(e).contains("Một dòng khai tối đa"));
    }

    @Test
    void openSchoolStillChecksEquipmentRows() {
        Map<Long, Result> results = validator.validate(school, rows());
        assertThat(results.get(1L).status()).isNotEqualTo(OnboardingValidator.SKIPPED);
    }

    /** Dòng ghi Mã cũ mà số lượng lớn hơn 1 phải bị báo ngay ở bước kiểm tra, đúng cột Mã cũ. */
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
