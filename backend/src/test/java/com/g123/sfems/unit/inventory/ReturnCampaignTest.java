package com.g123.sfems.unit.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.domain.school.inventory.InventoryCampaign.Status;
import com.g123.sfems.domain.system.notification.NotificationLevel;
import com.g123.sfems.domain.system.notification.NotificationType;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Trả lại đợt kiểm kê. Số UTCID theo bộ unit test. */
class ReturnCampaignTest extends CampaignFixture {

    static final String REASON = "Bổ sung số công văn và tệp kế hoạch kiểm kê";
    static final String NO_REASON = "Ghi lý do trả lại để chuyên viên biết phải sửa gì";
    static final String NOT_PENDING = "Đợt kiểm kê không ở trạng thái chờ duyệt";

    void fails(Status status, String note, String message) {
        loginSo(129L);
        campaign(status, true);
        assertThatThrownBy(() -> service.returnToDraft(20L, note)).isInstanceOf(FieldValidationException.class)
                .hasMessage(message);
    }

    @Test @DisplayName("returnCampaign UTCID01")
    void u01() {
        loginSo(129L);
        campaign(Status.PENDING, true);
        InventoryCampaign c = service.returnToDraft(20L, REASON);
        assertThat(c.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(c.getApprovalNote()).isEqualTo(REASON);
        verify(notifications).notify(any(NotificationType.class), eq(130L), any(NotificationLevel.class),
                eq("Đợt kiểm kê bị trả lại: " + TITLE), anyString(), anyString());
    }

    @Test @DisplayName("returnCampaign UTCID02")
    void u02() {
        loginSo(129L);
        campaign(Status.PENDING, true);
        InventoryCampaign c = service.returnToDraft(20L, "  " + REASON + "  ");
        assertThat(c.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(c.getApprovalNote()).isEqualTo(REASON);
    }

    @Test @DisplayName("returnCampaign UTCID03")
    void u03() { fails(Status.PENDING, null, NO_REASON); }

    @Test @DisplayName("returnCampaign UTCID04")
    void u04() { fails(Status.PENDING, "   ", NO_REASON); }

    @Test @DisplayName("returnCampaign UTCID05")
    void u05() { fails(Status.DRAFT, REASON, NOT_PENDING); }

    @Test @DisplayName("returnCampaign UTCID06")
    void u06() { fails(Status.APPROVED, REASON, NOT_PENDING); }

    @Test @DisplayName("returnCampaign UTCID07")
    void u07() {
        loginSchool(806L, 805L);
        campaign(Status.PENDING, false);
        assertThatThrownBy(() -> service.returnToDraft(20L, REASON)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(NOT_FOUND_20);
    }

    @Test @DisplayName("returnCampaign UTCID08")
    void u08() {
        loginSo(129L);
        author = null;
        campaign(Status.PENDING, true);
        assertThat(service.returnToDraft(20L, REASON).getStatus()).isEqualTo(Status.DRAFT);
        verifyNoInteractions(notifications);
    }
}
