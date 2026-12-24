package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lập kế hoạch mua sắm, {@code ProcurementPlanService.create}. Số utcid theo sheet createPlan của bộ unit test. Ngày lập do
 * hệ thống đặt là 23/11/2026, kế hoạch chỉ lập được trong năm học của nó hoặc năm học liền trước.
 */
class ProcurementPlanServiceCreateTest extends ProcurementPlanServiceTestBase {

    static final String TITLE = "Kế hoạch mua sắm thiết bị năm 2027";
    static final long NAM_HOC_2026_2027 = 7L;

    DepartmentOfEducation soHcm;

    @BeforeEach
    void setUp() {
        soHcm = ProcurementFixtures.body(SO_HCM);
        when(bodies.get(SO_HCM)).thenReturn(soHcm);
        when(jdbc.queryForList(contains("SELECT code FROM procurement_plans"), eq(String.class), any()))
                .thenReturn(List.of());
    }

    static ProcurementPlanService.Input input(String title, Integer budgetYear, Long schoolYearId) {
        return new ProcurementPlanService.Input(null, title, budgetYear, schoolYearId, null, null, null, null);
    }

    void expectError(ProcurementPlanService.Input in, String message) {
        assertThatThrownBy(() -> service.create(in))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("UTCID01 - N: chuyên viên Sở lập kế hoạch → Nháp, mã KHMS-2027-001")
    void utcid01() {
        ProcurementPlan plan = service.create(input(TITLE, 2027, null));
        assertThat(plan.getStatus()).isEqualTo(ProcurementPlan.Status.DRAFT);
        assertThat(plan.getCode()).isEqualTo("KHMS-2027-001");
        assertThat(plan.getManagingBody()).isSameAs(soHcm);
        assertThat(plan.getPlanDate()).isEqualTo(ProcurementFixtures.HOM_NAY);
        verify(repository).save(plan);
    }

    @Test
    @DisplayName("UTCID02 - N: đã có KHMS-2027-001 và KHMS-2027-005 → mã tiếp theo KHMS-2027-006")
    void utcid02() {
        when(jdbc.queryForList(contains("SELECT code FROM procurement_plans"), eq(String.class), eq("KHMS-2027-%")))
                .thenReturn(List.of("KHMS-2027-001", "KHMS-2027-005"));
        assertThat(service.create(input("Kế hoạch mua sắm bổ sung năm 2027", 2027, null)).getCode())
                .isEqualTo("KHMS-2027-006");
    }

    @Test
    @DisplayName("UTCID03 - N: chọn năm học 2026-2027 → năm ngân sách 2027")
    void utcid03() {
        SchoolYear year = new SchoolYear();
        year.setEndDate(LocalDate.of(2027, 5, 31));
        when(schoolYears.get(NAM_HOC_2026_2027)).thenReturn(year);
        ProcurementPlan plan = service.create(input("Kế hoạch mua sắm năm học 2026-2027", null, NAM_HOC_2026_2027));
        assertThat(plan.getBudgetYear()).isEqualTo(2027);
        assertThat(plan.getSchoolYear()).isSameAs(year);
    }

    @Test
    @DisplayName("UTCID04 - A: thiếu tên kế hoạch (MSG23)")
    void utcid04() {
        expectError(input(null, 2027, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("UTCID05 - B: tên kế hoạch chỉ có khoảng trắng (MSG23)")
    void utcid05() {
        expectError(input("   ", 2027, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("UTCID06 - A: không chọn năm học / năm ngân sách (MSG23)")
    void utcid06() {
        expectError(input(TITLE, null, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("UTCID07 - B: năm ngân sách 1999")
    void utcid07() {
        expectError(input(TITLE, 1999, null), "Năm ngân sách không hợp lệ");
    }

    @Test
    @DisplayName("UTCID08 - B: năm ngân sách 2000")
    void utcid08() {
        assertThat(service.create(input(TITLE, 2000, null)).getCode()).isEqualTo("KHMS-2000-001");
    }

    @Test
    @DisplayName("UTCID09 - B: năm ngân sách 2100")
    void utcid09() {
        assertThat(service.create(input(TITLE, 2100, null)).getBudgetYear()).isEqualTo(2100);
    }

    @Test
    @DisplayName("UTCID10 - B: năm ngân sách 2101")
    void utcid10() {
        expectError(input(TITLE, 2101, null), "Năm ngân sách không hợp lệ");
    }

    @Test
    @DisplayName("UTCID11 - A: cán bộ thiết bị trường lập kế hoạch (MSG22)")
    void utcid11() {
        loginAs(ProcurementFixtures.canBoThietBi());
        expectError(input(TITLE, 2027, null), "Chỉ tài khoản thuộc Sở mới lập được kế hoạch mua sắm");
    }

    @Test
    // UTCID12 (403) kiểm ở ProcurementPlanAdminForbiddenTest, quyền chặn ở controller nên service không chặn theo vai.
    @DisplayName("Service lập kế hoạch cho Sở được chọn khi tài khoản không gắn Sở")
    void createForChosenBody() {
        loginAs(ProcurementFixtures.quanTriVien());
        ProcurementPlanService.Input in = new ProcurementPlanService.Input(SO_HCM, TITLE, 2027, null, null, null,
                null, null);
        assertThat(service.create(in).getManagingBody()).isSameAs(soHcm);
    }

    @Test
    @DisplayName("UTCID13 - A: quản trị viên không chọn Sở (MSG22)")
    void utcid13() {
        loginAs(ProcurementFixtures.quanTriVien());
        expectError(input(TITLE, 2027, null), "Chỉ tài khoản thuộc Sở mới lập được kế hoạch mua sắm");
    }

    @Test
    @DisplayName("UTCID14 - N: gửi ngày lập và ghi chú → ngày lập vẫn là hôm nay, trim tên và ghi chú")
    void utcid14() {
        ProcurementPlanService.Input in = new ProcurementPlanService.Input(null, "  " + TITLE + "  ", 2027, null,
                LocalDate.of(2026, 12, 1), "  Ưu tiên phòng thí nghiệm Vật lý  ", null, null);
        ProcurementPlan plan = service.create(in);
        assertThat(plan.getTitle()).isEqualTo(TITLE);
        // Ngày lập do hệ thống đặt, ngày gửi lên bị bỏ qua.
        assertThat(plan.getPlanDate()).isEqualTo(ProcurementFixtures.HOM_NAY);
        assertThat(plan.getNote()).isEqualTo("Ưu tiên phòng thí nghiệm Vật lý");
    }

    SchoolYear schoolYear(long id, String name, LocalDate start, LocalDate end) {
        SchoolYear year = new SchoolYear();
        year.setName(name);
        year.setStartDate(start);
        year.setEndDate(end);
        when(schoolYears.get(id)).thenReturn(year);
        return year;
    }

    @Test
    @DisplayName("Chọn năm học 2024-2025 đã qua → ngày lập 23/11/2026 không hợp với năm học")
    void pastSchoolYearIsRejected() {
        schoolYear(5L, "Năm học 2024-2025", LocalDate.of(2024, 9, 5), LocalDate.of(2025, 5, 31));
        expectError(input("Kế hoạch mua sắm năm học 2024-2025", null, 5L),
                "Ngày lập 23/11/2026 không hợp với năm học 2024-2025 — kế hoạch lập trong năm học đó hoặc năm học liền"
                        + " trước (từ 05/09/2023 đến 31/05/2025)");
    }

    @Test
    @DisplayName("Chọn năm học 2027-2028 (năm học liền sau) → lập được, năm ngân sách 2028")
    void nextSchoolYearIsAccepted() {
        schoolYear(8L, "Năm học 2027-2028", LocalDate.of(2027, 9, 5), LocalDate.of(2028, 5, 31));
        ProcurementPlan plan = service.create(input("Kế hoạch mua sắm năm học 2027-2028", null, 8L));
        assertThat(plan.getBudgetYear()).isEqualTo(2028);
        assertThat(plan.getPlanDate()).isEqualTo(ProcurementFixtures.HOM_NAY);
    }

    @Test
    @DisplayName("Chọn năm học 2028-2029 (còn xa) → ngày lập 23/11/2026 không hợp với năm học")
    void farSchoolYearIsRejected() {
        schoolYear(9L, "Năm học 2028-2029", LocalDate.of(2028, 9, 5), LocalDate.of(2029, 5, 31));
        expectError(input("Kế hoạch mua sắm năm học 2028-2029", null, 9L),
                "Ngày lập 23/11/2026 không hợp với năm học 2028-2029 — kế hoạch lập trong năm học đó hoặc năm học liền"
                        + " trước (từ 05/09/2027 đến 31/05/2029)");
    }

    @Test
    @DisplayName("UTCID18 - A: chỉ gửi năm ngân sách 2024 đã qua → lấy năm học 2023-2024, ngày lập không hợp với năm học")
    void utcid18() {
        SchoolYear year = new SchoolYear();
        year.setName("Năm học 2023-2024");
        year.setStartDate(LocalDate.of(2023, 9, 5));
        year.setEndDate(LocalDate.of(2024, 5, 31));
        when(jdbc.queryForList(contains("FROM school_years"), eq(Long.class), eq(2024))).thenReturn(List.of(77L));
        when(schoolYears.get(77L)).thenReturn(year);
        expectError(input(TITLE, 2024, null), "không hợp với năm học 2023-2024 — kế hoạch lập trong năm học đó");
    }
}
