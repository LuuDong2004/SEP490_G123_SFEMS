package com.g123.sfems.module.school.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.domain.school.inventory.InventoryCampaign.Status;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * KK-T16 — cơ quan phát động đóng / mở lại được đợt đã duyệt: trước đây cờ {@code closed} có trong CSDL và được các
 * luật kiểm tra mà không có lối nào để bật, nên đợt không bao giờ đóng.
 */
class InventoryCampaignCloseTest {

    InventoryFixture f;

    @BeforeEach
    void setUp() {
        f = new InventoryFixture();
        f.soSpecialist();
        when(f.campaignRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("donglv2", null, "inventory_campaigns:write"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approvedCampaignCanBeClosedAndReopened() {
        InventoryCampaign campaign = f.campaign(20L, Status.APPROVED, false);
        assertThat(f.campaignService.actions(campaign)).contains("close").doesNotContain("reopen");

        assertThat(f.campaignService.close(20L).isClosed()).isTrue();
        assertThat(f.campaignService.actions(campaign)).contains("reopen").doesNotContain("close");

        f.openTwins(0);
        assertThat(f.campaignService.reopen(20L).isClosed()).isFalse();
    }

    @Test
    void draftCampaignCannotBeClosed() {
        f.campaign(20L, Status.DRAFT, false);
        assertThatThrownBy(() -> f.campaignService.close(20L)).isInstanceOf(FieldValidationException.class)
                .hasMessage("Chỉ đóng được đợt đã duyệt, phát động tới các trường");
        verify(f.campaignRepository, never()).save(any());
    }

    @Test
    void reopeningRefusedWhenAnotherOpenCampaignHasTheSameCutoff() {
        f.campaign(20L, Status.APPROVED, true);
        f.openTwins(1);
        assertThatThrownBy(() -> f.campaignService.reopen(20L)).isInstanceOf(FieldValidationException.class);
    }
}
