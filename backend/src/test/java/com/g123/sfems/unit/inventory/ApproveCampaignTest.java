package com.g123.sfems.unit.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.domain.school.inventory.InventoryCampaign.Status;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit test duyệt đợt kiểm kê, theo bảng UTCID. */
class ApproveCampaignTest extends CampaignFixture {

    static final String OK = "Đồng ý phát động";

    void approved(String note, String expectedNote) {
        loginSo(129L);
        campaign(Status.PENDING, true);
        InventoryCampaign c = service.approve(20L, note);
        assertThat(c.getStatus()).isEqualTo(Status.APPROVED);
        assertThat(c.getApprovalNote()).isEqualTo(expectedNote);
    }

    void fails(Status status, String message) {
        loginSo(129L);
        campaign(status, true);
        assertThatThrownBy(() -> service.approve(20L, OK)).isInstanceOf(FieldValidationException.class)
                .hasMessage(message);
    }

    @Test @DisplayName("approveCampaign UTCID01")
    void u01() { approved(OK, OK); }

    @Test @DisplayName("approveCampaign UTCID02")
    void u02() { approved("  " + OK + "  ", OK); }

    @Test @DisplayName("approveCampaign UTCID03")
    void u03() { approved(null, null); }

    @Test @DisplayName("approveCampaign UTCID04")
    void u04() { approved("   ", null); }

    @Test @DisplayName("approveCampaign UTCID05")
    void u05() { fails(Status.DRAFT, "Đợt kiểm kê không ở trạng thái chờ duyệt"); }

    @Test @DisplayName("approveCampaign UTCID06")
    void u06() { fails(Status.APPROVED, "Đợt kiểm kê không ở trạng thái chờ duyệt"); }

    @Test @DisplayName("approveCampaign UTCID07")
    void u07() {
        loginSchool(806L, 805L);
        campaign(Status.PENDING, false);
        assertThatThrownBy(() -> service.approve(20L, OK)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(NOT_FOUND_20);
    }

    @Test @DisplayName("approveCampaign UTCID08")
    void u08() {
        twins = 1;
        fails(Status.PENDING,
                "Cơ quan đã có một đợt kiểm kê đang mở có ngày hiệu lực 26/11/2026 — mở đợt đó thay vì lập đợt mới");
    }
}
