package com.g123.sfems.module.system.approvalflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.school.voucher.ApprovalStep;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** HT-08: bước null không gây lỗi 500, vẫn bỏ trùng và xếp Trường trước Sở. */
class ApprovalFlowNormalizeTest {

    @Test
    void nullStepsAreDropped() {
        assertThat(ApprovalFlowService.normalize(
                Arrays.asList(null, ApprovalStep.MANAGING_BODY, ApprovalStep.SCHOOL, ApprovalStep.SCHOOL)))
                .containsExactly(ApprovalStep.SCHOOL, ApprovalStep.MANAGING_BODY);
    }
}
