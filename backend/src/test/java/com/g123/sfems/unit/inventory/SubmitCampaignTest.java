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

/** Unit test trình đợt kiểm kê, theo bảng UTCID. */
class SubmitCampaignTest extends CampaignFixture {

    void notified(long user) {
        verify(notifications).notify(any(NotificationType.class), eq(user), any(NotificationLevel.class),
                eq("Đợt kiểm kê chờ duyệt: " + TITLE), anyString(), anyString());
    }

    void fails(Status status, String message) {
        loginSo(130L);
        campaign(status, true);
        assertThatThrownBy(() -> service.submit(20L)).isInstanceOf(FieldValidationException.class)
                .hasMessage(message);
    }

    @Test @DisplayName("submitCampaign UTCID01")
    void u01() {
        loginSo(130L);
        campaign(Status.DRAFT, true);
        assertThat(service.submit(20L).getStatus()).isEqualTo(Status.PENDING);
        notified(129L);
    }

    @Test @DisplayName("submitCampaign UTCID02")
    void u02() {
        loginSo(130L);
        campaign(Status.DRAFT, true).setApprovalNote("Bổ sung số công văn");
        InventoryCampaign c = service.submit(20L);
        assertThat(c.getStatus()).isEqualTo(Status.PENDING);
        assertThat(c.getApprovalNote()).isNull();
    }

    @Test @DisplayName("submitCampaign UTCID03")
    void u03() {
        loginSo(130L);
        leaders.clear();
        campaign(Status.DRAFT, true);
        assertThat(service.submit(20L).getStatus()).isEqualTo(Status.PENDING);
        verifyNoInteractions(notifications);
    }

    @Test @DisplayName("submitCampaign UTCID04")
    void u04() {
        loginSo(130L);
        leaders.add(130L);
        campaign(Status.DRAFT, true);
        assertThat(service.submit(20L).getStatus()).isEqualTo(Status.PENDING);
        notified(129L);
        notified(130L);
    }

    @Test @DisplayName("submitCampaign UTCID05")
    void u05() {
        fails(Status.PENDING, "Đợt kiểm kê đang chờ Lãnh đạo Sở duyệt — không sửa, xoá hay đổi tệp được");
    }

    @Test @DisplayName("submitCampaign UTCID06")
    void u06() {
        fails(Status.APPROVED, "Đợt kiểm kê đã được duyệt, phát động tới các trường — không sửa, xoá hay đổi tệp được nữa");
    }

    @Test @DisplayName("submitCampaign UTCID07")
    void u07() {
        loginSchool(805L, 805L);
        campaign(Status.DRAFT, false); // trường không thấy đợt nháp của Sở
        assertThatThrownBy(() -> service.submit(20L)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(NOT_FOUND_20);
    }

    @Test @DisplayName("submitCampaign UTCID08")
    void u08() {
        twins = 1;
        fails(Status.DRAFT,
                "Cơ quan đã có một đợt kiểm kê đang mở có ngày hiệu lực 26/11/2026 — mở đợt đó thay vì lập đợt mới");
    }

    @Test @DisplayName("submitCampaign UTCID10")
    void u10() {
        loginSo(130L);
        noCampaign();
        assertThatThrownBy(() -> service.submit(99L)).isInstanceOf(ResourceNotFoundException.class).hasMessage(
                "Không tìm thấy đợt kiểm kê (mã số 99) — có thể đã bị xoá hoặc nằm ngoài phạm vi dữ liệu của bạn");
    }
}
