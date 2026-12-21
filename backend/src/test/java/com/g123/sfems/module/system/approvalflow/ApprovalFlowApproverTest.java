package com.g123.sfems.module.system.approvalflow;

import static com.g123.sfems.domain.school.voucher.ApprovalStep.MANAGING_BODY;
import static com.g123.sfems.domain.school.voucher.ApprovalStep.SCHOOL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.module.system.approvalflow.ApprovalFlowService.FlowRequest;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * HT-08: không lưu luồng có bước mà không vai nào của cấp đó mang quyền duyệt loại phiếu, vì phiếu trình lên sẽ kẹt ở bước
 * đó. Chạy trong giao dịch của test nên quyền và luồng đổi ở đây được cuộn lại.
 */
@SpringBootTest
@Transactional
class ApprovalFlowApproverTest {

    @Autowired
    ApprovalFlowService flows;

    @Autowired
    JdbcTemplate jdbc;

    private void revokeFromSo(String permission) {
        jdbc.update("""
                DELETE FROM role_permissions rp USING roles r, permissions p
                WHERE rp.role_id = r.id AND rp.permission_id = p.id AND r.role_type = 'SO' AND p.code = ?""", permission);
    }

    @Test
    @DisplayName("Thêm bước Sở duyệt phiếu ghi tăng khi chưa vai Sở nào có quyền duyệt → báo lỗi, chưa lưu luồng")
    void stepWithoutApproverIsRefused() {
        revokeFromSo("equipment_intakes:approve");
        List<String> before = jdbc.queryForList("SELECT steps FROM approval_flows WHERE resource = 'equipment_intakes'",
                String.class);
        assertThatThrownBy(() -> flows.save("equipment_intakes", new FlowRequest(List.of(SCHOOL, MANAGING_BODY), null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Chưa có vai nào của Sở có quyền duyệt phiếu ghi tăng — cấp quyền duyệt cho một vai của Sở ở"
                        + " màn Vai trò rồi mới thêm bước Sở duyệt");
        assertThat(jdbc.queryForList("SELECT steps FROM approval_flows WHERE resource = 'equipment_intakes'",
                String.class)).isEqualTo(before);
    }

    @Test
    @DisplayName("Cấp quyền duyệt phiếu ghi tăng cho một vai của Sở rồi thêm bước Sở duyệt → lưu được")
    void stepWithApproverIsSaved() {
        revokeFromSo("equipment_intakes:approve");
        int granted = jdbc.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT r.id, p.id FROM roles r, permissions p
                WHERE r.code = 'SO_LEADER' AND p.code = 'equipment_intakes:approve'""");
        Assumptions.assumeTrue(granted == 1, "Thiếu vai SO_LEADER hoặc quyền duyệt phiếu ghi tăng");
        assertThat(flows.save("equipment_intakes", new FlowRequest(List.of(SCHOOL, MANAGING_BODY), null)).steps())
                .containsExactly(SCHOOL, MANAGING_BODY);
    }

    @Test
    @DisplayName("Thêm bước Sở duyệt biên bản kiểm kê → báo Sở không duyệt được loại phiếu này")
    void tierThatCannotHoldThePermissionIsRefused() {
        assertThatThrownBy(() -> flows.save("inventory_sessions", new FlowRequest(List.of(SCHOOL, MANAGING_BODY), null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessage("Sở không duyệt được biên bản kiểm kê — bỏ bước Sở duyệt khỏi luồng");
    }

    @Test
    @DisplayName("Luồng chỉ có bước trường duyệt, trường có vai mang quyền duyệt → lưu được")
    void schoolStepIsSaved() {
        assertThat(flows.save("inventory_sessions", new FlowRequest(List.of(SCHOOL), null)).steps())
                .containsExactly(SCHOOL);
    }
}
