package com.g123.sfems.unit.procurement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.RowCallbackHandler;

/** Sheet "setPlanProposals" — ProcurementPlanService.setProposals. */
class SetPlanProposalsTest extends PlanUnitFixtures {

    ProcurementPlan plan;
    /** MS-79000786-26-0021 (THPT Nguyễn Thị Minh Khai, 5 máy chiếu). */
    PurchaseProposal p21;
    /** Đề xuất người dùng xem được trong số id truyền vào. */
    final List<PurchaseProposal> visible = new ArrayList<>();
    /** plan_id đang giữ mỗi đề xuất, đọc trong câu SELECT ... FOR UPDATE. */
    final Map<Long, Long> lockedPlan = new LinkedHashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        plan = plan(Status.DRAFT);
        givenPlan(plan);
        p21 = proposal(21L, CODE_21, school(SCHOOL_NTMK, "THPT Nguyễn Thị Minh Khai"), VoucherStatus.APPROVED, 2027,
                HUNG, line(211L, "Máy chiếu đa năng", 5, new BigDecimal("15000000"), null));
        when(managedSchools.bodyOf(SCHOOL_NTMK)).thenReturn(HCM);
        when(managedSchools.bodyOf(SCHOOL_CVA)).thenReturn(HANOI);

        Specification<PurchaseProposal> all = (root, q, cb) -> null;
        when(rowLevel.scope(eq(PurchaseProposal.class), any())).thenReturn(all);
        when(proposals.findAll(any(Specification.class))).thenReturn(visible);
        doAnswer(inv -> {
            RowCallbackHandler handler = inv.getArgument(1);
            for (Map.Entry<Long, Long> e : lockedPlan.entrySet()) {
                ResultSet rs = mock(ResultSet.class);
                when(rs.getLong(1)).thenReturn(e.getKey());
                when(rs.getLong(2)).thenReturn(e.getValue() == null ? 0L : e.getValue());
                when(rs.wasNull()).thenReturn(e.getValue() == null);
                handler.processRow(rs);
            }
            return null;
        }).when(jdbc).query(startsWith("SELECT id, plan_id FROM purchase_proposals"), any(RowCallbackHandler.class),
                ArgumentMatchers.<Object>any());
    }

    void givenCandidate(PurchaseProposal p, Long heldByPlan) {
        visible.add(p);
        lockedPlan.put(p.getId(), heldByPlan);
    }

    void expectError(List<Long> ids, String message) {
        assertThatThrownBy(() -> service.setProposals(PLAN_ID, ids))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
    }

    @Test
    @DisplayName("setPlanProposals UTCID01")
    void utcid01() {
        givenCandidate(p21, null);
        ProcurementPlan result = service.setProposals(PLAN_ID, List.of(21L));
        assertThat(result).isSameAs(plan);
        assertThat(p21.getPlan()).isSameAs(plan);
        assertThat(p21.getLines().get(0).getPlannedQuantity()).isEqualTo(5);
        verify(proposals).persist(p21);
    }

    @Test
    @DisplayName("setPlanProposals UTCID02")
    void utcid02() {
        p21.setPlan(plan);
        p21.getLines().get(0).setPlannedQuantity(5);
        inPlan.add(p21);
        service.setProposals(PLAN_ID, List.of());
        assertThat(p21.getPlan()).isNull();
        assertThat(p21.getLines().get(0).getPlannedQuantity()).isNull();
        verify(proposals).persist(p21);
    }

    @Test
    @DisplayName("setPlanProposals UTCID03")
    void utcid03() {
        p21.setStatus(VoucherStatus.PENDING);
        givenCandidate(p21, null);
        expectError(List.of(21L), "Đề xuất " + CODE_21 + " chưa được duyệt hoặc đã nằm trong kế hoạch khác");
        assertThat(p21.getPlan()).isNull();
    }

    @Test
    @DisplayName("setPlanProposals UTCID04")
    void utcid04() {
        givenCandidate(p21, 2L);
        expectError(List.of(21L), "Đề xuất " + CODE_21 + " chưa được duyệt hoặc đã nằm trong kế hoạch khác");
        verify(proposals, never()).persist(p21);
    }

    @Test
    @DisplayName("setPlanProposals UTCID05")
    void utcid05() {
        p21.setPlan(plan);
        p21.getLines().get(0).setPlannedQuantity(2);
        inPlan.add(p21);
        givenCandidate(p21, PLAN_ID);
        service.setProposals(PLAN_ID, List.of(21L));
        assertThat(p21.getPlan()).isSameAs(plan);
        assertThat(p21.getLines().get(0).getPlannedQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("setPlanProposals UTCID06")
    void utcid06() {
        lockedPlan.put(99L, null);
        expectError(List.of(99L), "Có đề xuất không tồn tại hoặc bạn không xem được");
    }

    @Test
    @DisplayName("setPlanProposals UTCID07")
    void utcid07() {
        // Đề xuất của trường thuộc Sở Hà Nội: phân quyền theo dòng không trả về cho chuyên viên Sở TP.HCM.
        lockedPlan.put(22L, null);
        expectError(List.of(22L), "Có đề xuất không tồn tại hoặc bạn không xem được");
    }

    @Test
    @DisplayName("setPlanProposals UTCID08")
    void utcid08() {
        plan.setStatus(Status.PENDING);
        givenCandidate(p21, null);
        expectError(List.of(21L), "Chỉ sửa được kế hoạch nháp");
        assertThat(p21.getPlan()).isNull();
    }

    @Test
    @DisplayName("setPlanProposals UTCID09")
    void utcid09() {
        loginAs(deptUser(LONG_HN, HANOI));
        givenCandidate(p21, null);
        expectError(List.of(21L), "Chỉ Sở lập kế hoạch mới sửa được kế hoạch này");
        assertThat(p21.getPlan()).isNull();
    }

    @Test
    @DisplayName("setPlanProposals UTCID10")
    void utcid10() {
        ProcurementPlan result = service.setProposals(PLAN_ID, null);
        assertThat(result).isSameAs(plan);
        assertThat(result.getStatus()).isEqualTo(Status.DRAFT);
        verify(proposals, never()).persist(any());
    }

    @Test
    @DisplayName("setPlanProposals UTCID11")
    void utcid11() {
        p21.setStatus(VoucherStatus.COMPLETED);
        givenCandidate(p21, null);
        expectError(List.of(21L), "Đề xuất " + CODE_21 + " chưa được duyệt hoặc đã nằm trong kế hoạch khác");
    }

    @Test
    @DisplayName("setPlanProposals UTCID12")
    void utcid12() {
        p21.setBudgetYear(2026);
        givenCandidate(p21, null);
        expectError(List.of(21L), "Đề xuất " + CODE_21 + " xin cho năm ngân sách 2026, kế hoạch lập cho năm 2027"
                + " — chỉ đưa vào kế hoạch đề xuất cùng năm ngân sách");
        assertThat(p21.getPlan()).isNull();
    }
}
