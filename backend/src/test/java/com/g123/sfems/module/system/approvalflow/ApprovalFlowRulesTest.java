package com.g123.sfems.module.system.approvalflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Luật lưu luồng phê duyệt (HT-08): không lưu luồng mà phiếu sẽ kẹt — biên bản kiểm kê không có cấp Sở vì cổng Sở không
 * duyệt được biên bản (KK-T21).
 */
@SpringBootTest
@Transactional
class ApprovalFlowRulesTest {

    @Autowired
    ApprovalFlowService flows;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void inventoryFlowRefusesManagingBodyStep() {
        assertThatThrownBy(() -> flows.save("inventory_sessions",
                new ApprovalFlowService.FlowRequest(List.of(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY), null)))
                .isInstanceOf(FieldValidationException.class).hasMessageContaining("cấp duyệt của trường");
    }

    @Test
    void storedManagingBodyStepIsNotAppliedToInventory() {
        // Cấu hình lưu từ trước khi có luật: phiếu mới không bị đưa tới cấp Sở.
        jdbc.update("DELETE FROM approval_flows WHERE resource = 'inventory_sessions'");
        jdbc.update("INSERT INTO approval_flows (resource, steps, created_at) VALUES ('inventory_sessions', 'SCHOOL,MANAGING_BODY', now())");

        assertThat(flows.list()).filteredOn(f -> f.resource().equals("inventory_sessions")).singleElement()
                .satisfies(f -> {
                    assertThat(f.steps()).containsExactly(ApprovalStep.SCHOOL);
                    assertThat(f.allowedSteps()).containsExactly(ApprovalStep.SCHOOL);
                });
    }

    @Test
    void intakeFlowStillTakesBothSteps() {
        var saved = flows.save("equipment_intakes",
                new ApprovalFlowService.FlowRequest(List.of(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY), null));
        assertThat(saved.steps()).containsExactly(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY);
    }
}
