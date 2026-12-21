package com.g123.sfems.unit.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.domain.school.procurement.PurchaseProposalLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService.PurchasedItem;
import com.g123.sfems.module.school.procurement.AdequacyService;
import com.g123.sfems.module.school.procurement.PurchaseProposalRepository;
import com.g123.sfems.module.school.procurement.PurchaseProposalService;
import com.g123.sfems.module.school.procurement.PurchaseProposalService.IntakePick;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherServiceDeps;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.jpa.domain.Specification;

/**
 * Lập phiếu ghi tăng từ đề xuất mua sắm, {@code PurchaseProposalService.createIntake}. Mọi phụ thuộc là mock.
 * Số UTCID theo sheet createIntakeFromPlan của bộ unit test.
 */
class CreateIntakeFromPlanTest {

    static final long PROPOSAL_ID = 425L;
    static final long SCHOOL_AN_NGHIA = 786L;
    static final long SCHOOL_AN_LAC = 805L;

    static final String NAME_543 = "Bộ thiết bị để vẽ trên bảng trong dạy học toán";
    static final String NAME_544 = "Bộ thiết bị dạy học về các đường cônic";
    static final String NAME_545 = "Bộ thiết bị dạy học về Thống kê và Xác suất";
    static final long CAT_543 = 9543L;
    static final long CAT_544 = 9544L;
    static final long CAT_545 = 9545L;

    PurchaseProposalRepository repository;
    RowLevelSecurity rowLevel;
    VoucherCampus campus;
    EntityManager entityManager;
    EquipmentIntakeService intakes;
    PurchaseProposalService service;

    PurchaseProposal proposal;
    /** Trường của tài khoản đang đăng nhập, dùng để giả lập phạm vi dữ liệu. */
    long loginSchool;
    Map<Long, Integer> received = new HashMap<>();
    Map<Long, Integer> pending = new HashMap<>();
    long nextIntakeId = 310L;

    @BeforeEach
    void setUp() {
        repository = mock(PurchaseProposalRepository.class);
        rowLevel = mock(RowLevelSecurity.class);
        campus = mock(VoucherCampus.class);
        entityManager = mock(EntityManager.class);
        intakes = mock(EquipmentIntakeService.class);
        VoucherServiceDeps deps = new VoucherServiceDeps(rowLevel, mock(VoucherWorkflow.class),
                mock(SchoolService.class), mock(RowLevelPrincipalResolver.class), entityManager,
                mock(VoucherForms.class), campus);
        service = new PurchaseProposalService(deps, repository, mock(EquipmentCatalogService.class),
                mock(AdequacyService.class), intakes);

        Specification<PurchaseProposal> any = (root, q, cb) -> null;
        lenient().when(rowLevel.<PurchaseProposal>byId(eq(PurchaseProposal.class), any(), any())).thenReturn(any);
        lenient().when(campus.<PurchaseProposal>pinned(any())).thenReturn(any);
        // Tài khoản chỉ thấy và ghi được đề xuất của trường mình.
        lenient().when(repository.findOne(any(Specification.class))).thenAnswer(inv ->
                proposal != null && proposal.getSchool().getId() == loginSchool
                        ? Optional.of(proposal) : Optional.empty());
        lenient().when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(intakes.receivedBySource(eq(PurchaseProposalService.RESOURCE), anyLong()))
                .thenAnswer(inv -> new HashMap<>(received));
        lenient().when(intakes.pendingBySource(eq(PurchaseProposalService.RESOURCE), anyLong()))
                .thenAnswer(inv -> new HashMap<>(pending));
        lenient().when(intakes.createFromPurchase(anyLong(), any(), any(), anyString(), any(), any(), any()))
                .thenAnswer(inv -> {
                    EquipmentIntake intake = new EquipmentIntake();
                    setId(intake, nextIntakeId++);
                    intake.setStatus(VoucherStatus.DRAFT);
                    return intake;
                });

        // Mặc định: cán bộ của THPT An Nghĩa, đề xuất đã hoàn tất với ba dòng 8, 3 và 38 bộ.
        loginSchool = SCHOOL_AN_NGHIA;
        proposal = proposal(VoucherStatus.COMPLETED, 8, 3, 38);
    }

    static void setId(Object entity, Long id) {
        Class<?> c = entity.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField("id");
                f.setAccessible(true);
                f.set(entity, id);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no id field on " + entity.getClass());
    }

    static <T> T newInstance(Class<T> type) {
        try {
            var ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static School school(long id, String name) {
        School s = newInstance(School.class);
        setId(s, id);
        s.setName(name);
        return s;
    }

    static PurchaseProposalLine line(long id, int no, long catalogId, String name, int planned, String price) {
        EquipmentCatalog catalog = new EquipmentCatalog();
        setId(catalog, catalogId);
        catalog.setCode("TB" + catalogId);
        catalog.setName(name);
        PurchaseProposalLine l = new PurchaseProposalLine();
        setId(l, id);
        l.setLineNo(no);
        l.setCatalog(catalog);
        l.setName(name);
        l.setUnitName("Bộ");
        l.setQuantity(planned);
        l.setPlannedQuantity(planned);
        l.setUnitPrice(new BigDecimal(price));
        return l;
    }

    PurchaseProposal proposal(VoucherStatus status, int q543, int q544, int q545) {
        PurchaseProposal p = new PurchaseProposal();
        setId(p, PROPOSAL_ID);
        p.setCode("MS-79000786-26-0001");
        p.setSchool(school(SCHOOL_AN_NGHIA, "THPT An Nghĩa"));
        p.setStatus(status);
        if (status == VoucherStatus.COMPLETED) {
            DepartmentOfEducation so = newInstance(DepartmentOfEducation.class);
            setId(so, 79L);
            so.setName("Sở GD&ĐT TP.HCM");
            ProcurementPlan plan = new ProcurementPlan();
            setId(plan, 2L);
            plan.setCode("KHMS-2027-002");
            plan.setManagingBody(so);
            p.setPlan(plan);
        }
        List<PurchaseProposalLine> lines = new ArrayList<>();
        lines.add(line(543, 1, CAT_543, NAME_543, q543, "1500000"));
        lines.add(line(544, 2, CAT_544, NAME_544, q544, "2000000"));
        lines.add(line(545, 3, CAT_545, NAME_545, q545, "1200000"));
        lines.forEach(l -> l.setProposal(p));
        p.getLines().addAll(lines);
        return p;
    }

    @SuppressWarnings("unchecked")
    List<PurchasedItem> capturedItems() {
        ArgumentCaptor<List<PurchasedItem>> items = ArgumentCaptor.forClass(List.class);
        verify(intakes).createFromPurchase(eq(SCHOOL_AN_NGHIA), eq(FundingSource.STATE_BUDGET), items.capture(),
                anyString(), eq(PROPOSAL_ID), eq("MS-79000786-26-0001"), any());
        return items.getValue();
    }

    void expectFieldError(List<IntakePick> picks, String message) {
        assertThatThrownBy(() -> service.createIntake(PROPOSAL_ID, picks))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(message);
        verify(intakes, never()).createFromPurchase(anyLong(), any(), any(), anyString(), any(), any(), any());
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID01")
    void utcid01() {
        EquipmentIntake intake = service.createIntake(PROPOSAL_ID, null);

        assertThat(intake.getId()).isEqualTo(310L);
        assertThat(intake.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        List<PurchasedItem> items = capturedItems();
        assertThat(items).extracting(PurchasedItem::catalogId).containsExactly(CAT_543, CAT_544, CAT_545);
        assertThat(items).extracting(PurchasedItem::quantity).containsExactly(8, 3, 38);
        verify(intakes).createFromPurchase(anyLong(), eq(FundingSource.STATE_BUDGET), any(), anyString(), any(),
                any(), eq("Sở GD&ĐT TP.HCM"));
        assertThat(proposal.getIntakeId()).isEqualTo(310L);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID02")
    void utcid02() {
        service.createIntake(PROPOSAL_ID, List.of(new IntakePick(543L, 5)));

        List<PurchasedItem> items = capturedItems();
        assertThat(items).hasSize(1);
        assertThat(items.get(0).name()).isEqualTo(NAME_543);
        assertThat(items.get(0).quantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID03")
    void utcid03() {
        service.createIntake(PROPOSAL_ID, List.of(new IntakePick(545L, 38)));

        List<PurchasedItem> items = capturedItems();
        assertThat(items).hasSize(1);
        assertThat(items.get(0).name()).isEqualTo(NAME_545);
        assertThat(items.get(0).quantity()).isEqualTo(38);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID04")
    void utcid04() {
        expectFieldError(List.of(new IntakePick(545L, 39)),
                "\"Bộ thiết bị dạy học về Thống kê và Xác suất\" chỉ còn 38 chưa nhập");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID05")
    void utcid05() {
        expectFieldError(List.of(new IntakePick(543L, 0)), "Vui lòng chọn ít nhất một thiết bị để nhập");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID06")
    void utcid06() {
        service.createIntake(PROPOSAL_ID, List.of(new IntakePick(544L, null)));

        List<PurchasedItem> items = capturedItems();
        assertThat(items).hasSize(1);
        assertThat(items.get(0).catalogId()).isEqualTo(CAT_544);
        assertThat(items.get(0).quantity()).isEqualTo(3);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID07")
    void utcid07() {
        // Dòng 650 thuộc đề xuất của trường khác.
        expectFieldError(List.of(new IntakePick(650L, 1)), "Dòng không thuộc đề xuất này");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID08")
    void utcid08() {
        proposal = proposal(VoucherStatus.APPROVED, 8, 3, 38);
        expectFieldError(null, "Chỉ lập phiếu ghi tăng cho đề xuất đã vào kế hoạch được duyệt");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID09")
    void utcid09() {
        // Phiếu ghi tăng trước đã nhập đủ cả ba dòng.
        received.putAll(Map.of(CAT_543, 8, CAT_544, 3, CAT_545, 38));
        proposal.setIntakeId(310L);
        expectFieldError(null, "Đề xuất này đã nhập đủ hàng");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID10")
    void utcid10() {
        // Đợt trước đã nhập 5 bộ của dòng 543.
        received.put(CAT_543, 5);
        proposal.setIntakeId(310L);
        nextIntakeId = 311L;

        service.createIntake(PROPOSAL_ID, null);

        List<PurchasedItem> items = capturedItems();
        assertThat(items).hasSize(3);
        assertThat(items).extracting(PurchasedItem::quantity).containsExactly(3, 3, 38);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID11")
    void utcid11() {
        proposal = proposal(VoucherStatus.COMPLETED, 0, 0, 0);
        expectFieldError(null,
                "Kế hoạch không đưa thiết bị nào của đề xuất này vào mua — không có gì để nhập");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID12")
    void utcid12() {
        // Đợt trước đã nhập đủ 8 bộ của dòng 543.
        received.put(CAT_543, 8);
        proposal.setIntakeId(310L);
        nextIntakeId = 311L;

        EquipmentIntake intake = service.createIntake(PROPOSAL_ID, null);

        assertThat(intake.getId()).isEqualTo(311L);
        List<PurchasedItem> items = capturedItems();
        assertThat(items).extracting(PurchasedItem::catalogId).containsExactly(CAT_544, CAT_545);
        assertThat(items).extracting(PurchasedItem::quantity).containsExactly(3, 38);
        assertThat(proposal.getIntakeId()).isEqualTo(310L);
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID13")
    void utcid13() {
        // Một phiếu nháp khác đang giữ đủ 38 bộ của dòng 545, phần này vẫn tính là đã nhập.
        received.put(CAT_545, 38);
        pending.put(CAT_545, 38);
        proposal.setIntakeId(310L);
        expectFieldError(List.of(new IntakePick(545L, 1)),
                "\"Bộ thiết bị dạy học về Thống kê và Xác suất\" chỉ còn 0 chưa nhập");
    }

    @Test
    @DisplayName("createIntakeFromPlan UTCID14")
    void utcid14() {
        // Hiệu trưởng THPT An Lạc không thấy đề xuất của THPT An Nghĩa.
        loginSchool = SCHOOL_AN_LAC;
        assertThatThrownBy(() -> service.createIntake(PROPOSAL_ID, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Không tìm thấy đề xuất mua sắm (mã số 425) — có thể đã bị xoá hoặc nằm ngoài "
                        + "phạm vi dữ liệu của bạn");
        verify(intakes, never()).createFromPurchase(anyLong(), any(), any(), anyString(), any(), any(), any());
    }
}
