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
 * Bộ dữ liệu mẫu cho unit test mua sắm, cũng là bộ dữ liệu ghi trong file Excel của bộ unit test nên đổi ở đây thì phải
 * đổi cả bên đó.
 *
 * <pre>
 * Sở        1   Sở GD&amp;ĐT TP.HCM            2   Sở GD&amp;ĐT Hà Nội
 * Trường 1503   THPT An Nghĩa (Sở 1)
 *         102   THPT An Lạc (Sở 1)
 *         201   THPT Chu Văn An (Sở 2)
 * Cơ sở     5   Cơ sở 1        6   Cơ sở 2   (của trường 1503)
 * Thiết bị 11   Máy chiếu đa năng          12   Bảng tương tác thông minh
 * Người   1201  Nguyễn Vũ Nghĩa   – cán bộ thiết bị THPT An Nghĩa (người lập đề xuất)
 *         1202  Trần Ngọc Tú        – Hiệu trưởng THPT An Nghĩa
 *         1203  Ngô Thanh Hà      – Phó hiệu trưởng, cơ sở 1
 *         1301  Lê Bảo Nam    – Hiệu trưởng THPT An Lạc
 *         1302  Phan Tuấn Đăng    – cán bộ thiết bị THPT An Lạc
 *          501  Trần Quốc Bảo     – Chuyên viên Sở GD&amp;ĐT TP.HCM
 *          502  Võ Thị Thu        – Phó Giám đốc Sở GD&amp;ĐT TP.HCM
 *          601  Đỗ Hoàng Long     – Chuyên viên Sở GD&amp;ĐT Hà Nội
 *          602  Bùi Thanh Hương   – Phó Giám đốc Sở GD&amp;ĐT Hà Nội
 *            1  Hoàng Văn Nam     – Quản trị viên hệ thống
 * </pre>
 *
 * Trường và Sở có constructor protected nên dùng mock, các entity còn lại dựng thật.
 */
public final class ProcurementFixtures {

    public static final long SO_HCM = 1L;
    public static final long SO_HN = 2L;
    public static final long AN_NGHIA = 1503L;
    public static final long AN_LAC = 102L;
    public static final long CVA = 201L;
    public static final long CS_1 = 5L;
    public static final long CS_2 = 6L;
    public static final long MAY_CHIEU = 11L;
    public static final long BANG_TUONG_TAC = 12L;
    public static final long U_NGHIA = 1201L;
    public static final long U_DANG = 1302L;
    /** Ngày hệ thống trong mọi test (ngày đề xuất / ngày lập kế hoạch do hệ thống đặt theo ngày này). */
    public static final LocalDate HOM_NAY = LocalDate.of(2026, 11, 23);
    public static final String PLAN_TITLE = "Kế hoạch mua sắm thiết bị năm 2027";

    private static final Map<Long, String> BODY_NAMES = Map.of(SO_HCM, "Sở GD&ĐT TP.HCM", SO_HN, "Sở GD&ĐT Hà Nội");
    private static final Map<Long, String> SCHOOL_NAMES = Map.of(AN_NGHIA, "THPT An Nghĩa",
            AN_LAC, "THPT An Lạc", CVA, "THPT Chu Văn An");
    private static final Map<Long, String> SCHOOL_CODES = Map.of(AN_NGHIA, "79000786", AN_LAC, "79000805", CVA, "01000201");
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

    /** Trường thuộc Sở {@code bodyId}, null là trường chưa được gán Sở. */
    public static School school(Long schoolId, Long bodyId) {
        School school = mock(School.class);
        lenient().when(school.getId()).thenReturn(schoolId);
        lenient().when(school.getName()).thenReturn(SCHOOL_NAMES.getOrDefault(schoolId, "THPT " + schoolId));
        lenient().when(school.getCode()).thenReturn(SCHOOL_CODES.get(schoolId));
        DepartmentOfEducation body = bodyId == null ? null : body(bodyId);
        lenient().when(school.getDepartmentOfEducation()).thenReturn(body);
        return school;
    }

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
        p.setCode("MS-" + SCHOOL_CODES.getOrDefault(school.getId(), "79000000") + "-26-" + String.format("%04d", id));
        p.setProposalDate(HOM_NAY);
        p.setBudgetYear(2027);
        p.replaceLines(List.of(lines));
        return p;
    }

    public static ProcurementPlan plan(Long id, Long bodyId, ProcurementPlan.Status status) {
        ProcurementPlan plan = withId(new ProcurementPlan(), id);
        plan.setManagingBody(body(bodyId));
        plan.setStatus(status);
        plan.setTitle(PLAN_TITLE);
        plan.setBudgetYear(2027);
        plan.setCode("KHMS-2027-" + String.format("%03d", id));
        return plan;
    }

    /** Nguyễn Vũ Nghĩa, cán bộ thiết bị THPT An Nghĩa. */
    public static RowLevelPrincipal canBoThietBi() {
        return schoolAccount(U_NGHIA, AN_NGHIA, null);
    }

    /** Trần Ngọc Tú, Hiệu trưởng THPT An Nghĩa. */
    public static RowLevelPrincipal hieuTruong() {
        return schoolAccount(1202L, AN_NGHIA, null);
    }

    /** Ngô Thanh Hà, Phó hiệu trưởng THPT An Nghĩa, chỉ quản lý cơ sở 1. */
    public static RowLevelPrincipal phoHieuTruongCoSo() {
        return schoolAccount(1203L, AN_NGHIA, CS_1);
    }

    /** Lê Bảo Nam, Hiệu trưởng THPT An Lạc. */
    public static RowLevelPrincipal hieuTruongAnLac() {
        return schoolAccount(1301L, AN_LAC, null);
    }

    /** Trần Quốc Bảo, Chuyên viên Sở GD&amp;ĐT TP.HCM. */
    public static RowLevelPrincipal chuyenVienSo() {
        return bodyAccount(501L, SO_HCM);
    }

    /** Võ Thị Thu, Phó Giám đốc Sở GD&amp;ĐT TP.HCM. */
    public static RowLevelPrincipal lanhDaoSo() {
        return bodyAccount(502L, SO_HCM);
    }

    /** Đỗ Hoàng Long, Chuyên viên Sở GD&amp;ĐT Hà Nội. */
    public static RowLevelPrincipal chuyenVienSoHaNoi() {
        return bodyAccount(601L, SO_HN);
    }

    /** Bùi Thanh Hương, Phó Giám đốc Sở GD&amp;ĐT Hà Nội. */
    public static RowLevelPrincipal lanhDaoSoHaNoi() {
        return bodyAccount(602L, SO_HN);
    }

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
