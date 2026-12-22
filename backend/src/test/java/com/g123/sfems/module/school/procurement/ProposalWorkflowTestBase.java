package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.AN_NGHIA;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.U_NGHIA;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.voucher.ApprovalStep;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.school.voucher.DocumentNumberService;
import com.g123.sfems.module.school.voucher.InventoryFreeze;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherEventRepository;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.system.approvalflow.ApprovalFlowService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Dựng chung cho các test duyệt đề xuất mua sắm. Logic duyệt nằm ở {@link VoucherWorkflow}, test trên một
 * PurchaseProposal thật với luồng trường rồi tới Sở.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class ProposalWorkflowTestBase {

    static final String RESOURCE = "purchase_proposals";

    @Mock VoucherEventRepository events;
    @Mock DocumentNumberService numbers;
    @Mock RowLevelPrincipalResolver principals;
    @Mock ManagedSchoolsCache managedSchools;
    @Mock JdbcTemplate jdbc;
    @Mock ApprovalFlowService approvalFlows;
    @Mock ApplicationEventPublisher publisher;
    @Mock InventoryFreeze inventoryFreeze;
    @Mock VoucherCampus campus;

    VoucherWorkflow workflow;
    School school;
    PurchaseProposal proposal;

    @BeforeEach
    void baseSetUp() {
        workflow = new VoucherWorkflow(events, numbers, principals, managedSchools, jdbc, approvalFlows, publisher,
                inventoryFreeze, campus);
        school = ProcurementFixtures.school(AN_NGHIA, SO_HCM);
        proposal = ProcurementFixtures.proposal(1L, school, VoucherStatus.PENDING);
        proposal.setSubmittedById(U_NGHIA);
        when(approvalFlows.chainOf(any())).thenReturn(List.of(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY));
    }

    void loginAs(RowLevelPrincipal principal) {
        when(principals.current()).thenReturn(Optional.ofNullable(principal));
    }

    /** Sự kiện duy nhất đã phát ra, kiểu Object vì các record sự kiện là package-private. */
    Object publishedEvent() {
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishEvent(event.capture());
        return event.getValue();
    }

    void atStep(ApprovalStep step) {
        proposal.setStatus(VoucherStatus.PENDING);
        proposal.setApprovalStep(step);
    }
}
