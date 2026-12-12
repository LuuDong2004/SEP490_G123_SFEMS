package com.g123.sfems.module.school.procurement;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Bộ dữ liệu mẫu cho unit test luồng BF-01 "Nhu cầu và kế hoạch mua sắm". Cùng bộ dữ liệu này được ghi trong file
 * Unit Test (Excel) — đổi ở đây thì đổi cả bên đó.
 *
 * <pre>
 * Sở        1   Sở GD&amp;ĐT TP.HCM            2   Sở GD&amp;ĐT Hà Nội
 * Trường  101   THPT Nguyễn Thị Minh Khai (Sở 1)
 *         102   THPT Lê Quý Đôn (Sở 1)
 *         201   THPT Chu Văn An (Sở 2)
 * Cơ sở     5   Cơ sở Lý Chính Thắng        6   Cơ sở Bà Huyện Thanh Quan   (của trường 101)
 * Thiết bị 11   Máy chiếu đa năng          12   Bảng tương tác thông minh
 * Người   1201  Nguyễn Văn Hùng   – cán bộ thiết bị THPT Nguyễn Thị Minh Khai (người lập đề xuất)
 *         1202  Lê Thị Mai        – Hiệu trưởng THPT Nguyễn Thị Minh Khai
 *         1203  Ngô Thanh Hà      – Phó hiệu trưởng, cơ sở Lý Chính Thắng
 *         1301  Phạm Minh Tuấn    – Hiệu trưởng THPT Lê Quý Đôn
 *         1302  Trần Thị Thanh    – cán bộ thiết bị THPT Lê Quý Đôn
 *          501  Trần Quốc Bảo     – Chuyên viên Sở GD&amp;ĐT TP.HCM
 *          502  Võ Thị Thu        – Phó Giám đốc Sở GD&amp;ĐT TP.HCM
 *          601  Đỗ Hoàng Long     – Chuyên viên Sở GD&amp;ĐT Hà Nội
 *          602  Bùi Thanh Hương   – Phó Giám đốc Sở GD&amp;ĐT Hà Nội
 *            1  Hoàng Văn Nam     – Quản trị viên hệ thống
 * </pre>
 *
 * School / DepartmentOfEducation có constructor protected nên dùng mock; các entity còn lại dựng thật.
 */
public final class ProcurementFixtures {

    public static final long SO_HCM = 1L;
    public static final long SO_HN = 2L;
    public static final long NTMK = 101L;
    public static final long LQD = 102L;
    public static final long CVA = 201L;
    public static final long CS_LY_CHINH_THANG = 5L;
    public static final long CS_BA_HUYEN_THANH_QUAN = 6L;
    public static final long MAY_CHIEU = 11L;
    public static final long BANG_TUONG_TAC = 12L;
    public static final long U_HUNG = 1201L;
    public static final long U_THANH = 1302L;
    /** Ngày hệ thống trong mọi test (ngày đề xuất / ngày lập kế hoạch do hệ thống đặt theo ngày này). */
    public static final LocalDate HOM_NAY = LocalDate.of(2026, 11, 23);
    public static final String PLAN_TITLE = "Kế hoạch mua sắm thiết bị năm 2027";

    private static final Map<Long, String> BODY_NAMES = Map.of(SO_HCM, "Sở GD&ĐT TP.HCM", SO_HN, "Sở GD&ĐT Hà Nội");
    private static final Map<Long, String> SCHOOL_NAMES = Map.of(NTMK, "THPT Nguyễn Thị Minh Khai",
            LQD, "THPT Lê Quý Đôn", CVA, "THPT Chu Văn An");
    private static final Map<Long, String> CATALOG_NAMES = Map.of(MAY_CHIEU, "Máy chiếu đa năng",
            BANG_TUONG_TAC, "Bảng tương tác thông minh");

    private ProcurementFixtures() {
    }

    public static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    public static DepartmentOfEducation body(Long id) {
        DepartmentOfEducation body = mock(DepartmentOfEducation.class);
        lenient().when(body.getId()).thenReturn(id);
        lenient().when(body.getName()).thenReturn(BODY_NAMES.getOrDefault(id, "Sở " + id));
        return body;
    }

    /** Trường {@code schoolId} thuộc Sở {@code bodyId} ({@code null} = trường chưa được gán Sở). */
    public static School school(Long schoolId, Long bodyId) {
        School school = mock(School.class);
        lenient().when(school.getId()).thenReturn(schoolId);
        lenient().when(school.getName()).thenReturn(SCHOOL_NAMES.getOrDefault(schoolId, "THPT " + schoolId));
        DepartmentOfEducation body = bodyId == null ? null : body(bodyId);
        lenient().when(school.getDepartmentOfEducation()).thenReturn(body);
        return school;
    }

    /** Thiết bị trong danh mục, tên theo bộ dữ liệu mẫu. */
    public static EquipmentCatalog catalog(Long id) {
        return catalog(id, CATALOG_NAMES.getOrDefault(id, "Thiết bị " + id));
    }

    public static EquipmentCatalog catalog(Long id, String name) {
        EquipmentCatalog catalog = withId(new EquipmentCatalog(), id);
        catalog.setCode("TB-" + id);
        catalog.setName(name);
        return catalog;
    }

    public static PurchaseProposalLine line(Long id, EquipmentCatalog catalog, Integer quantity, BigDecimal price) {
        PurchaseProposalLine line = withId(new PurchaseProposalLine(), id);
        line.setLineNo(1);
        line.setKind(PurchaseProposalLine.Kind.NEW);
        line.setCatalog(catalog);
        line.setName(catalog.getName());
        line.setQuantity(quantity);
        line.setUnitPrice(price);
        return line;
    }

    public static PurchaseProposal proposal(Long id, School school, VoucherStatus status, PurchaseProposalLine... lines) {
        PurchaseProposal p = withId(new PurchaseProposal(), id);
        p.setSchool(school);
        p.setStatus(status);
        p.setCode("MS-2027-" + String.format("%03d", id));
        p.setProposalDate(HOM_NAY);
        p.setBudgetYear(2027);
        p.replaceLines(List.of(lines));
        return p;
    }

    /** Kế hoạch "Kế hoạch mua sắm thiết bị năm 2027", mã KHMS-2027-00{id}. */
    public static ProcurementPlan plan(Long id, Long bodyId, ProcurementPlan.Status status) {
        ProcurementPlan plan = withId(new ProcurementPlan(), id);
        plan.setManagingBody(body(bodyId));
        plan.setStatus(status);
        plan.setTitle(PLAN_TITLE);
        plan.setBudgetYear(2027);
        plan.setCode("KHMS-2027-" + String.format("%03d", id));
        return plan;
    }

    // ------------------------------------------------------------------ tài khoản đăng nhập

    /** Nguyễn Văn Hùng – cán bộ thiết bị THPT Nguyễn Thị Minh Khai. */
    public static RowLevelPrincipal canBoThietBi() {
        return schoolAccount(U_HUNG, NTMK, null);
    }

    /** Lê Thị Mai – Hiệu trưởng THPT Nguyễn Thị Minh Khai. */
    public static RowLevelPrincipal hieuTruong() {
        return schoolAccount(1202L, NTMK, null);
    }

    /** Ngô Thanh Hà – Phó hiệu trưởng THPT Nguyễn Thị Minh Khai, chỉ quản lý cơ sở Lý Chính Thắng. */
    public static RowLevelPrincipal phoHieuTruongCoSo() {
        return schoolAccount(1203L, NTMK, CS_LY_CHINH_THANG);
    }

    /** Phạm Minh Tuấn – Hiệu trưởng THPT Lê Quý Đôn. */
    public static RowLevelPrincipal hieuTruongLeQuyDon() {
        return schoolAccount(1301L, LQD, null);
    }

    /** Trần Quốc Bảo – Chuyên viên Sở GD&ĐT TP.HCM. */
    public static RowLevelPrincipal chuyenVienSo() {
        return bodyAccount(501L, SO_HCM);
    }

    /** Võ Thị Thu – Phó Giám đốc Sở GD&ĐT TP.HCM. */
    public static RowLevelPrincipal lanhDaoSo() {
        return bodyAccount(502L, SO_HCM);
    }

    /** Đỗ Hoàng Long – Chuyên viên Sở GD&ĐT Hà Nội. */
    public static RowLevelPrincipal chuyenVienSoHaNoi() {
        return bodyAccount(601L, SO_HN);
    }

    /** Bùi Thanh Hương – Phó Giám đốc Sở GD&ĐT Hà Nội. */
    public static RowLevelPrincipal lanhDaoSoHaNoi() {
        return bodyAccount(602L, SO_HN);
    }

    /** Hoàng Văn Nam – Quản trị viên hệ thống. */
    public static RowLevelPrincipal quanTriVien() {
        return new RowLevelPrincipal(1L, null, null, null, Set.of("ADMIN"), Set.of());
    }

    private static RowLevelPrincipal schoolAccount(long userId, Long schoolId, Long campusId) {
        return new RowLevelPrincipal(userId, schoolId, null, campusId, Set.of("SCHOOL_STAFF"), Set.of());
    }

    private static RowLevelPrincipal bodyAccount(long userId, Long bodyId) {
        return new RowLevelPrincipal(userId, null, bodyId, null, Set.of("DEPT_STAFF"), Set.of());
    }
}
