package com.g123.sfems.unit.procurement;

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
import com.g123.sfems.domain.school.procurement.ProcurementPlan.Status;
import com.g123.sfems.module.school.procurement.ProcurementPlanController;
import com.g123.sfems.module.school.procurement.ProcurementPlanService.Input;
import com.g123.sfems.shared.exception.FieldValidationException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/** Lập kế hoạch mua sắm, {@code ProcurementPlanService.create}. Số UTCID theo sheet createPlan của bộ unit test. */
class CreatePlanTest extends PlanUnitFixtures {

    DepartmentOfEducation hcm;

    @BeforeEach
    void setUp() {
        hcm = body(HCM);
        when(bodies.get(HCM)).thenReturn(hcm);
    }

    static Input input(Long body, String title, Integer budgetYear, Long schoolYearId, LocalDate planDate, String note) {
        return new Input(body, title, budgetYear, schoolYearId, planDate, note, null, null);
    }

    void givenExistingCodes(int year, List<String> codes) {
        when(jdbc.queryForList(contains("SELECT code FROM procurement_plans"), eq(String.class),
                eq("KHMS-" + year + "-%"))).thenReturn(codes);
    }

    void expectError(Input in, String message) {
        assertThatThrownBy(() -> service.create(in))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("createPlan UTCID01")
    void utcid01() {
        ProcurementPlan plan = service.create(input(null, TITLE, 2027, null, null, null));
        assertThat(plan.getCode()).isEqualTo("KHMS-2027-001");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
        assertThat(plan.getManagingBody()).isSameAs(hcm);
        assertThat(plan.getTitle()).isEqualTo(TITLE);
        assertThat(plan.getBudgetYear()).isEqualTo(2027);
        assertThat(plan.getPlanDate()).isEqualTo(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        verify(repository).save(plan);
    }

    @Test
    @DisplayName("createPlan UTCID02")
    void utcid02() {
        givenExistingCodes(2027, List.of("KHMS-2027-001", "KHMS-2027-005"));
        ProcurementPlan plan = service.create(input(null, "Kế hoạch mua sắm bổ sung năm 2027", 2027, null, null, null));
        assertThat(plan.getCode()).isEqualTo("KHMS-2027-006");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }

    @Test
    @DisplayName("createPlan UTCID03")
    void utcid03() {
        SchoolYear year = withId(new SchoolYear(), 7L);
        year.setEndDate(LocalDate.of(2027, 5, 31));
        when(schoolYears.get(7L)).thenReturn(year);
        ProcurementPlan plan = service.create(input(null, "Kế hoạch mua sắm năm học 2026-2027", null, 7L, null, null));
        assertThat(plan.getBudgetYear()).isEqualTo(2027);
        assertThat(plan.getSchoolYear()).isSameAs(year);
        assertThat(plan.getCode()).isEqualTo("KHMS-2027-001");
    }

    @Test
    @DisplayName("createPlan UTCID04")
    void utcid04() {
        expectError(input(null, null, 2027, null, null, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("createPlan UTCID05")
    void utcid05() {
        expectError(input(null, "   ", 2027, null, null, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("createPlan UTCID06")
    void utcid06() {
        expectError(input(null, TITLE, null, null, null, null), "Vui lòng nhập tên kế hoạch và chọn năm học");
    }

    @Test
    @DisplayName("createPlan UTCID07")
    void utcid07() {
        expectError(input(null, TITLE, 1999, null, null, null), "Năm ngân sách không hợp lệ");
    }

    @Test
    @DisplayName("createPlan UTCID08")
    void utcid08() {
        ProcurementPlan plan = service.create(input(null, TITLE, 2000, null, null, null));
        assertThat(plan.getCode()).isEqualTo("KHMS-2000-001");
        assertThat(plan.getBudgetYear()).isEqualTo(2000);
    }

    @Test
    @DisplayName("createPlan UTCID09")
    void utcid09() {
        ProcurementPlan plan = service.create(input(null, TITLE, 2100, null, null, null));
        assertThat(plan.getBudgetYear()).isEqualTo(2100);
        assertThat(plan.getCode()).isEqualTo("KHMS-2100-001");
    }

    @Test
    @DisplayName("createPlan UTCID10")
    void utcid10() {
        expectError(input(null, TITLE, 2101, null, null, null), "Năm ngân sách không hợp lệ");
    }

    @Test
    @DisplayName("createPlan UTCID11")
    void utcid11() {
        loginAs(schoolUser(NGHIA, SCHOOL_AN_NGHIA));
        expectError(input(null, TITLE, 2027, null, null, null),
                "Chỉ tài khoản thuộc Sở mới lập được kế hoạch mua sắm");
    }

    /** Quyền chặn bằng @PreAuthorize ở controller, unit test không có Spring Security nên chỉ kiểm annotation. */
    @Test
    @DisplayName("createPlan UTCID12")
    void utcid12() throws Exception {
        Method create = ProcurementPlanController.class.getMethod("create", ProcurementPlanController.Request.class);
        PreAuthorize rule = create.getAnnotation(PreAuthorize.class);
        assertThat(rule).isNotNull();
        assertThat(rule.value()).isEqualTo("hasAuthority('procurement_plans:write')");
    }

    @Test
    @DisplayName("createPlan UTCID13")
    void utcid13() {
        loginAs(admin());
        expectError(input(null, TITLE, 2027, null, null, null),
                "Chỉ tài khoản thuộc Sở mới lập được kế hoạch mua sắm");
    }

    @Test
    @DisplayName("createPlan UTCID14")
    void utcid14() {
        ProcurementPlan plan = service.create(input(null, "  Kế hoạch mua sắm thiết bị năm 2027  ", 2027, null,
                LocalDate.of(2026, 12, 1), "  Ưu tiên phòng thí nghiệm Vật lý  "));
        assertThat(plan.getTitle()).isEqualTo(TITLE);
        // Ngày lập do hệ thống đặt, ngày gửi lên bị bỏ qua.
        assertThat(plan.getPlanDate()).isEqualTo(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
        assertThat(plan.getNote()).isEqualTo("Ưu tiên phòng thí nghiệm Vật lý");
        assertThat(plan.getStatus()).isEqualTo(Status.DRAFT);
    }
}
