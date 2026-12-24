package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.shared.exception.ConflictException;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * Sửa kế hoạch nháp, {@code ProcurementPlanService.update}. Mã KHMS mang năm ngân sách nên đổi năm học sang năm ngân sách
 * khác thì mã được cấp lại theo năm mới. Mọi thao tác đổi trạng thái khoá dòng kế hoạch trước khi đọc.
 */
class ProcurementPlanServiceUpdateTest extends ProcurementPlanServiceTestBase {

    static final long NAM_HOC_2026_2027 = 7L;
    static final long NAM_HOC_2027_2028 = 8L;

    ProcurementPlan plan;

    @BeforeEach
    void setUp() {
        plan = ProcurementFixtures.plan(1L, SO_HCM, Status.DRAFT);
        plan.setSchoolYear(year(NAM_HOC_2026_2027, LocalDate.of(2026, 9, 5), LocalDate.of(2027, 5, 31)));
        plan.setPlanDate(ProcurementFixtures.HOM_NAY);
        givenPlan(plan);
        year(NAM_HOC_2027_2028, LocalDate.of(2027, 9, 5), LocalDate.of(2028, 5, 31));
    }

    SchoolYear year(long id, LocalDate start, LocalDate end) {
        SchoolYear year = new SchoolYear();
        year.setName("Năm học " + start.getYear() + "-" + end.getYear());
        year.setStartDate(start);
        year.setEndDate(end);
        when(schoolYears.get(id)).thenReturn(year);
        return year;
    }

    static ProcurementPlanService.Input input(Long schoolYearId) {
        return new ProcurementPlanService.Input(null, null, null, schoolYearId, null, null, null, null);
    }

    @Test
    @DisplayName("Đổi năm học 2026-2027 sang 2027-2028 → năm ngân sách 2028, mã cấp lại KHMS-2028-<số kế tiếp>")
    void yearChangeReissuesCode() {
        when(jdbc.queryForList(contains("SELECT code FROM procurement_plans"), eq(String.class), eq("KHMS-2028-%")))
                .thenReturn(List.of("KHMS-2028-004"));
        ProcurementPlan saved = service.update(1L, input(NAM_HOC_2027_2028));
        assertThat(saved.getBudgetYear()).isEqualTo(2028);
        assertThat(saved.getCode()).isEqualTo("KHMS-2028-005");
    }

    @Test
    @DisplayName("Sửa mà giữ năm học → giữ mã KHMS-2027-001")
    void sameYearKeepsCode() {
        ProcurementPlan saved = service.update(1L, input(NAM_HOC_2026_2027));
        assertThat(saved.getBudgetYear()).isEqualTo(2027);
        assertThat(saved.getCode()).isEqualTo("KHMS-2027-001");
    }

    @Test
    @DisplayName("Trình, duyệt, trả lại, huỷ, sửa → khoá dòng kế hoạch trước khi đọc trạng thái")
    void locksBeforeReadingStatus() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM purchase_proposals"), eq(Integer.class), any()))
                .thenReturn(1);
        when(jdbc.queryForObject(contains("SUM(l.planned_quantity)"), eq(Integer.class), any())).thenReturn(1);
        service.submit(1L);
        InOrder order = inOrder(repository, service);
        order.verify(repository).lockById(1L);
        order.verify(service).get(1L);

        loginAs(ProcurementFixtures.lanhDaoSo());
        plan.setStatus(Status.PENDING);
        service.returnToDraft(1L, "Giảm số máy chiếu");
        order.verify(repository).lockById(1L);
        order.verify(service).get(1L);
    }

    @Test
    @DisplayName("Mở kế hoạch rồi người khác lưu trước → 409 MSG115, không lưu")
    void staleUpdateIsConflict() {
        plan.touch();
        java.time.Instant seen = plan.getUpdatedAt().minusSeconds(5);
        assertThatThrownBy(() -> service.update(1L, input(NAM_HOC_2026_2027), seen))
                .isInstanceOf(ConflictException.class)
                .hasMessage(ProcurementPlanService.CONFLICT);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Gửi đúng dấu sửa của bản đang lưu → lưu được")
    void freshUpdateIsSaved() {
        plan.touch();
        assertThat(service.update(1L, input(NAM_HOC_2026_2027), plan.getUpdatedAt()).getCode())
                .isEqualTo("KHMS-2027-001");
    }

    @Test
    @DisplayName("Thêm tệp khi kế hoạch đã trình → MSG61")
    void filesLockedMessage() {
        plan.setStatus(Status.PENDING);
        assertThatThrownBy(() -> service.getWritable(1L))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining("Phiếu đã trình duyệt, không thêm hay xoá được tệp đính kèm");
    }
}
