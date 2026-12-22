package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.BANG_TUONG_TAC;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.AN_LAC;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.MAY_CHIEU;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.AN_NGHIA;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.U_NGHIA;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.U_DANG;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.catalog;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.line;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.proposal;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.school;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.VoucherEvent;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Duyệt kế hoạch mua sắm, {@code ProcurementPlanService.approve}. Số utcid theo sheet approvePlan của bộ unit test.
 * Người duyệt là Phó Giám đốc Sở, người lập là chuyên viên Sở. Kế hoạch gồm hai đề xuất MS-79000786-26-0021 và MS-79000805-26-0022 của
 * hai trường.
 */
class ProcurementPlanServiceApproveTest extends ProcurementPlanServiceTestBase {

    static final long TRAN_QUOC_BAO = 501L;
    static final String MESSAGE = "Đưa vào kế hoạch mua sắm \"Kế hoạch mua sắm thiết bị năm 2027\" (năm 2027) đã được duyệt";

    ProcurementPlan plan;
    List<PurchaseProposal> inPlan = new ArrayList<>();
    PurchaseProposal p1;
    PurchaseProposal p2;

    @BeforeEach
    void setUp() {
        loginAs(ProcurementFixtures.lanhDaoSo());
        plan = ProcurementFixtures.plan(1L, SO_HCM, Status.PENDING);
        givenPlan(plan);
        givenUnpriced(1L, List.of());
        givenAuthor(1L, TRAN_QUOC_BAO);
        p1 = proposal(21L, school(AN_NGHIA, SO_HCM), VoucherStatus.APPROVED,
                line(211L, catalog(MAY_CHIEU), 5, new BigDecimal("15500000")));
        p1.setSubmittedById(U_NGHIA);
        p2 = proposal(22L, school(AN_LAC, SO_HCM), VoucherStatus.APPROVED,
                line(221L, catalog(BANG_TUONG_TAC), 2, new BigDecimal("42000000")));
        p2.setSubmittedById(U_DANG);
        when(rowLevel.<List<PurchaseProposal>>asSystem(eq("procurement_plans.approve"), any(Supplier.class))).thenReturn(inPlan);
    }

    void expectError(String message) {
        assertThatThrownBy(() -> service.approve(1L, null))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(workflow, never()).complete(any(), anyString(), any());
        verify(repository, never()).save(any());
        verify(workflow, never()).log(anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("UTCID01 - N: duyệt kế hoạch 2 đề xuất → Đã duyệt, 2 đề xuất Hoàn tất, ghi quá trình duyệt, báo trường và người lập (MSG11)")
    void utcid01() {
        inPlan.addAll(List.of(p1, p2));
        ProcurementPlan result = service.approve(1L, "  Đồng ý mua sắm  ");
        assertThat(result.getStatus()).isEqualTo(Status.APPROVED);
        assertThat(result.getApprovedAt()).isNotNull();
        assertThat(result.getApprovalNote()).isEqualTo("Đồng ý mua sắm");
        verify(workflow).log(ProcurementPlanService.RESOURCE, 1L, VoucherEvent.Action.APPROVE, VoucherStatus.PENDING,
                VoucherStatus.APPROVED, ApprovalStep.MANAGING_BODY, "Đồng ý mua sắm");
        verify(workflow).complete(p1, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(workflow).complete(p2, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, U_NGHIA, NotificationLevel.SUCCESS,
                "Đề xuất mua sắm MS-79000786-26-0021 đã vào kế hoạch được duyệt", MESSAGE + ".", "/purchase-proposals/show/21");
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, U_DANG, NotificationLevel.SUCCESS,
                "Đề xuất mua sắm MS-79000805-26-0022 đã vào kế hoạch được duyệt", MESSAGE + ".", "/purchase-proposals/show/22");
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, TRAN_QUOC_BAO, NotificationLevel.SUCCESS,
                "Kế hoạch mua sắm đã được duyệt: Kế hoạch mua sắm thiết bị năm 2027", "Ý kiến: Đồng ý mua sắm",
                "/procurement-plans/show/1");
    }

    @Test
    @DisplayName("UTCID02 - N: đề xuất không còn Đã duyệt thì bỏ qua, chỉ hoàn tất đề xuất Đã duyệt")
    void utcid02() {
        p2.setStatus(VoucherStatus.COMPLETED);
        inPlan.addAll(List.of(p1, p2));
        service.approve(1L, null);
        verify(workflow).complete(p1, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(workflow, never()).complete(eq(p2), anyString(), any());
    }

    @Test
    @DisplayName("UTCID03 - A: còn dòng chưa có đơn giá (MSG50)")
    void utcid03() {
        inPlan.add(p1);
        givenUnpriced(1L, List.of("MS-79000786-26-0021 · Máy chiếu đa năng"));
        expectError("Nhập đơn giá cho 1 thiết bị trước khi trình / duyệt kế hoạch (MS-79000786-26-0021 · Máy chiếu đa năng)");
        assertThat(plan.getStatus()).isEqualTo(Status.PENDING);
    }

    @Test
    @DisplayName("UTCID04 - A: kế hoạch đang Nháp")
    void utcid04() {
        plan.setStatus(Status.DRAFT);
        expectError("Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("UTCID05 - A: kế hoạch đã Đã duyệt")
    void utcid05() {
        plan.setStatus(Status.APPROVED);
        expectError("Kế hoạch không ở trạng thái chờ duyệt");
    }

    @Test
    @DisplayName("UTCID06 - A: lãnh đạo Sở GD&ĐT Hà Nội duyệt (MSG27)")
    void utcid06() {
        loginAs(ProcurementFixtures.lanhDaoSoHaNoi());
        expectError("Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
    }

    @Test
    @DisplayName("UTCID07 - A: cán bộ thiết bị trường duyệt (MSG27)")
    void utcid07() {
        loginAs(ProcurementFixtures.canBoThietBi());
        expectError("Chỉ lãnh đạo Sở lập kế hoạch mới duyệt được kế hoạch này");
    }

    @Test
    @DisplayName("UTCID08 - B: ý kiến duyệt chỉ có khoảng trắng → lưu trống")
    void utcid08() {
        inPlan.add(p1);
        assertThat(service.approve(1L, "   ").getApprovalNote()).isNull();
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, TRAN_QUOC_BAO, NotificationLevel.SUCCESS,
                "Kế hoạch mua sắm đã được duyệt: Kế hoạch mua sắm thiết bị năm 2027", "Lãnh đạo Sở đã duyệt kế hoạch.",
                "/procurement-plans/show/1");
    }

    @Test
    @DisplayName("UTCID09 - B: kế hoạch không còn đề xuất nào → vẫn duyệt, không hoàn tất gì")
    void utcid09() {
        assertThat(service.approve(1L, null).getStatus()).isEqualTo(Status.APPROVED);
        verify(workflow, never()).complete(any(), anyString(), any());
    }

    @Test
    // UTCID10 (403) kiểm ở ProcurementPlanAdminForbiddenTest, quyền chặn ở controller nên service không chặn theo vai.
    @DisplayName("Service duyệt được khi tài khoản không gắn Sở")
    void approveWithoutBodyAccount() {
        loginAs(ProcurementFixtures.quanTriVien());
        inPlan.add(p1);
        assertThat(service.approve(1L, null).getStatus()).isEqualTo(Status.APPROVED);
    }

    @Test
    @DisplayName("UTCID11 - N: MS-79000805-26-0022 bị đưa 0 ở mọi dòng → rời kế hoạch, giữ Đã duyệt, báo THPT An Lạc")
    void utcid11() {
        p2.getLines().forEach(l -> l.setPlannedQuantity(0));
        p2.setPlan(plan);
        inPlan.addAll(List.of(p1, p2));
        String text = "Không đưa vào kế hoạch mua sắm \"Kế hoạch mua sắm thiết bị năm 2027\" (năm 2027): mọi thiết bị"
                + " đều để số lượng 0. Đề xuất trở lại Đã duyệt, chờ kế hoạch sau.";
        service.approve(1L, null);
        verify(workflow).complete(p1, PurchaseProposalService.RESOURCE, MESSAGE);
        verify(workflow, never()).complete(eq(p2), anyString(), any());
        assertThat(p2.getStatus()).isEqualTo(VoucherStatus.APPROVED);
        assertThat(p2.getPlan()).isNull();
        assertThat(p2.getLines().get(0).getPlannedQuantity()).isNull();
        verify(workflow).remark(p2, PurchaseProposalService.RESOURCE, VoucherEvent.Action.RETURN, text);
        verify(notifications).notify(NotificationType.VOUCHER_RESULT, U_DANG, NotificationLevel.WARNING,
                "Đề xuất mua sắm MS-79000805-26-0022 chưa được đưa vào kế hoạch", text, "/purchase-proposals/show/22");
    }
}
