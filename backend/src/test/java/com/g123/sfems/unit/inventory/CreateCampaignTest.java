package com.g123.sfems.unit.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.domain.school.inventory.InventoryCampaign.Status;
import com.g123.sfems.module.school.inventory.InventoryCampaignService.Input;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Unit test lập đợt kiểm kê, theo bảng UTCID. */
class CreateCampaignTest extends CampaignFixture {

    static final String DOC = "4125/SGDĐT-KHTC";
    static final String NOTE = "Kiêm kê, rà soát toàn bộ thiết bị trong toàn trường, để ra số liệu báo cáo kiểm kê toàn địa bàn năm 2027";
    static final LocalDate CUT = LocalDate.of(2026, 11, 26);
    static final LocalDate END = LocalDate.of(2026, 12, 31);
    static final String OUT_OF_YEAR = "Ngày hiệu lực phải trong Năm học 2026-2027 (từ 05/09/2026 đến trước 05/09/2027)";

    static Input in(Long body, Long yearId, String title, String doc, LocalDate cut, LocalDate end, String note) {
        return new Input(body, yearId, title, doc, cut, end, note);
    }

    static Input ok() {
        return in(null, 4L, TITLE, DOC, CUT, END, NOTE);
    }

    void fails(Input input, String message) {
        assertThatThrownBy(() -> service.create(input)).isInstanceOf(FieldValidationException.class)
                .hasMessage(message);
    }

    InventoryCampaign draft(Input input) {
        InventoryCampaign c = service.create(input);
        assertThat(c.getStatus()).isEqualTo(Status.DRAFT);
        return c;
    }

    @Test @DisplayName("createCampaign UTCID01")
    void u01() {
        loginSo(130L);
        InventoryCampaign c = draft(ok());
        assertThat(c.getManagingBody()).isSameAs(so);
        assertThat(c.getSchoolYear()).isSameAs(year);
        assertThat(c.getTitle()).isEqualTo(TITLE);
        assertThat(c.getDocumentNo()).isEqualTo(DOC);
        verifyNoInteractions(notifications, publisher);
    }

    @Test @DisplayName("createCampaign UTCID02")
    void u02() {
        loginSo(130L);
        InventoryCampaign c = draft(in(null, 4L, "  " + TITLE + "  ", "  " + DOC + " ", CUT, END, NOTE));
        assertThat(c.getTitle()).isEqualTo(TITLE);
        assertThat(c.getDocumentNo()).isEqualTo(DOC);
    }

    @Test @DisplayName("createCampaign UTCID03")
    void u03() {
        loginSo(130L);
        InventoryCampaign c = draft(in(null, 4L, TITLE, "   ", CUT, END, "   "));
        assertThat(c.getDocumentNo()).isNull();
        assertThat(c.getNote()).isNull();
    }

    @Test @DisplayName("createCampaign UTCID04")
    void u04() {
        loginSo(130L);
        assertThat(draft(in(null, 4L, TITLE, DOC, CUT, CUT, NOTE)).getDeadline()).isEqualTo(CUT);
    }

    @Test @DisplayName("createCampaign UTCID05")
    void u05() {
        loginSo(130L);
        fails(in(null, 4L, TITLE, DOC, CUT, LocalDate.of(2026, 11, 25), NOTE),
                "Ngày kết thúc không được trước ngày hiệu lực");
    }

    @Test @DisplayName("createCampaign UTCID06")
    void u06() {
        loginSo(130L);
        fails(in(null, 4L, null, DOC, CUT, END, NOTE), "Vui lòng nhập tên đợt kiểm kê");
    }

    @Test @DisplayName("createCampaign UTCID07")
    void u07() {
        loginSo(130L);
        fails(in(null, 4L, "   ", DOC, CUT, END, NOTE), "Vui lòng nhập tên đợt kiểm kê");
    }

    @Test @DisplayName("createCampaign UTCID08")
    void u08() {
        loginSo(130L);
        fails(in(null, 4L, TITLE, DOC, null, END, NOTE), "Vui lòng chọn ngày hiệu lực");
    }

    @Test @DisplayName("createCampaign UTCID09")
    void u09() {
        loginSo(130L);
        fails(in(null, 4L, TITLE, DOC, CUT, null, NOTE), "Vui lòng chọn ngày kết thúc");
    }

    @Test @DisplayName("createCampaign UTCID10")
    void u10() {
        loginSo(130L);
        twins = 1;
        fails(ok(), "Cơ quan đã có một đợt kiểm kê có ngày hiệu lực 26/11/2026 — mở đợt đó thay vì lập đợt mới");
    }

    @Test @DisplayName("createCampaign UTCID11")
    void u11() {
        loginSo(130L);
        twins = 0; // không có đợt nào khác cùng ngày hiệu lực
        draft(ok());
    }

    @Test @DisplayName("createCampaign UTCID13")
    void u13() {
        loginAdmin();
        fails(ok(), "Chỉ Sở phát động được đợt kiểm kê");
    }

    @Test @DisplayName("createCampaign UTCID14")
    void u14() {
        loginSchool(200L, 786L);
        fails(in(1L, 4L, TITLE, DOC, CUT, END, NOTE), "Chỉ Sở phát động được đợt kiểm kê");
    }

    @Test @DisplayName("createCampaign UTCID15")
    void u15() {
        loginSo(130L);
        draft(in(null, 4L, TITLE, DOC, LocalDate.of(2026, 9, 5), LocalDate.of(2026, 9, 30), NOTE));
    }

    @Test @DisplayName("createCampaign UTCID16")
    void u16() {
        loginSo(130L);
        fails(in(null, 4L, TITLE, DOC, LocalDate.of(2026, 9, 4), LocalDate.of(2026, 9, 30), NOTE), OUT_OF_YEAR);
    }

    @Test @DisplayName("createCampaign UTCID17")
    void u17() {
        loginSo(130L);
        fails(in(null, 4L, TITLE, DOC, LocalDate.of(2027, 9, 5), LocalDate.of(2027, 9, 30), NOTE), OUT_OF_YEAR);
    }

    @Test @DisplayName("createCampaign UTCID18")
    void u18() {
        loginSo(130L);
        assertThat(draft(in(null, null, TITLE, DOC, CUT, END, NOTE)).getSchoolYear()).isSameAs(year);
    }

    @Test @DisplayName("createCampaign UTCID19")
    void u19() {
        loginSo(130L);
        yearIds.clear();
        fails(in(null, null, TITLE, DOC, CUT, END, NOTE), "Ngày hiệu lực không thuộc năm học nào đã khai");
    }
}
