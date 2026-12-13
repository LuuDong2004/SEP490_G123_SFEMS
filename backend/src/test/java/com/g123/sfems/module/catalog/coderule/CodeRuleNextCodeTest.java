package com.g123.sfems.module.catalog.coderule;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.catalog.coderule.CodeRule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mã tiếp theo" ở màn Quy tắc sinh mã phải là mã hệ thống cấp thật (DM-TC-22): bộ đếm lùi sau mã đã có thì cả màn
 * quy tắc, ô mã điền sẵn và lần cấp đều nhảy qua mã đã có, "Đã cấp đến số" không nhỏ hơn số ngay trước mã đó.
 */
@SpringBootTest
@Transactional
class CodeRuleNextCodeTest {

    private static final String TARGET = "school_years";

    @Autowired
    CodeGenerator generator;

    @Autowired
    CodeRuleService service;

    @Autowired
    CodeRuleRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("t", "t",
                "code_rules:read", "code_rules:write"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** Quy tắc năm học với bộ đếm về 0 trong khi danh mục đã có mã theo khuôn — đúng cảnh của ca kiểm thử. */
    private CodeRule laggingRule() {
        jdbc.update("UPDATE code_rules SET current_number = 0, active = true WHERE target = ?", TARGET);
        CodeRule rule = repository.findByTarget(TARGET).orElse(null);
        Assumptions.assumeTrue(rule != null, "Thiếu quy tắc sinh mã năm học");
        Assumptions.assumeTrue(generator.largestIssued(TARGET, rule.getPrefix(), rule.getSuffix()).isPresent(),
                "Danh mục năm học chưa có mã theo khuôn của quy tắc");
        return rule;
    }

    @Test
    void ruleScreenShowsTheCodeThatIsIssued() {
        CodeRule rule = laggingRule();
        String suggested = generator.peek(TARGET).orElseThrow();
        CodeRuleResponse shown = CodeRuleResponse.from(rule, null, generator);

        assertThat(shown.nextCode()).isEqualTo(suggested);
        assertThat(shown.nextCode()).isNotEqualTo(rule.format(1));
        assertThat(shown.currentNumber()).isPositive();
        assertThat(rule.format(shown.currentNumber() + 1)).isEqualTo(shown.nextCode());
        // Lần cấp thật (form giữ nguyên mã gợi ý) ra đúng mã đã hiện.
        assertThat(generator.resolveOnCreate(TARGET, suggested)).isEqualTo(shown.nextCode());
    }

    @Test
    void renamingALaggingRuleIsNotRejected() {
        CodeRule rule = laggingRule();
        long shown = CodeRuleResponse.from(rule, null, generator).currentNumber();
        // Form gửi lại nguyên số đang hiện khi chỉ sửa tên.
        CodeRule saved = service.update(rule.getId(), new CodeRulePatchRequest(null, "Quy tắc năm học (đổi tên)", null,
                null, null, rule.getTarget(), rule.getPrefix(), rule.getSuffix(), rule.getNumberLength(), shown));
        assertThat(saved.getName()).isEqualTo("Quy tắc năm học (đổi tên)");
        assertThat(CodeRuleResponse.from(saved, null, generator).nextCode()).isEqualTo(generator.peek(TARGET).orElseThrow());
    }
}
