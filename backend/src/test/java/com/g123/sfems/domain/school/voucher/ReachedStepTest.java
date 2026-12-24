package com.g123.sfems.domain.school.voucher;

import static com.g123.sfems.domain.school.voucher.ApprovalStep.MANAGING_BODY;
import static com.g123.sfems.domain.school.voucher.ApprovalStep.SCHOOL;
import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import org.junit.jupiter.api.Test;

/** {@code reachedStep} giữ cấp duyệt cao nhất phiếu từng lên tới, qua các lần trình, duyệt, trả lại và từ chối. */
class ReachedStepTest {

    @Test
    void furthestPicksTheHigherLevelAndTreatsNullAsNotYetSubmitted() {
        assertThat(ApprovalStep.furthest(null, null)).isNull();
        assertThat(ApprovalStep.furthest(null, SCHOOL)).isEqualTo(SCHOOL);
        assertThat(ApprovalStep.furthest(MANAGING_BODY, null)).isEqualTo(MANAGING_BODY);
        assertThat(ApprovalStep.furthest(SCHOOL, MANAGING_BODY)).isEqualTo(MANAGING_BODY);
        assertThat(ApprovalStep.furthest(MANAGING_BODY, SCHOOL)).isEqualTo(MANAGING_BODY);
    }

    @Test
    void draftHasReachedNothing() {
        assertThat(new PurchaseProposal().getReachedStep()).isNull();
    }

    @Test
    void pendingAtSchoolHasNotReachedTheManagingBody() {
        PurchaseProposal proposal = new PurchaseProposal();
        proposal.setApprovalStep(SCHOOL); // cán bộ trình, chờ lãnh đạo trường

        assertThat(proposal.getReachedStep()).isEqualTo(SCHOOL);
    }

    @Test
    void reachedStepNeverGoesBackWhenThePendingStepIsCleared() {
        PurchaseProposal proposal = new PurchaseProposal();
        proposal.setApprovalStep(SCHOOL); // cán bộ trình
        proposal.setApprovalStep(MANAGING_BODY); // lãnh đạo trường duyệt, lên Sở
        proposal.setApprovalStep(null); // Sở trả lại, từ chối hoặc duyệt xong

        assertThat(proposal.getApprovalStep()).isNull();
        assertThat(proposal.getReachedStep()).isEqualTo(MANAGING_BODY);

        proposal.setApprovalStep(SCHOOL); // cán bộ trình lại
        assertThat(proposal.getReachedStep()).isEqualTo(MANAGING_BODY);
    }

    @Test
    void rejectedAtSchoolStaysAtSchool() {
        PurchaseProposal proposal = new PurchaseProposal();
        proposal.setApprovalStep(SCHOOL);
        proposal.setApprovalStep(null); // lãnh đạo trường từ chối

        assertThat(proposal.getReachedStep()).isEqualTo(SCHOOL);
    }
}
