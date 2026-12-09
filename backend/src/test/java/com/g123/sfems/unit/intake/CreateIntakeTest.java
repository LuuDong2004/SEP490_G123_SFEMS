package com.g123.sfems.unit.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.acquisitionmethod.AcquisitionMethod;
import com.g123.sfems.domain.catalog.enums.AssetCategory;
import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.equipmentcatalog.EquipmentCatalog;
import com.g123.sfems.domain.catalog.equipmentcatalog.TrackingType;
import com.g123.sfems.domain.catalog.originsource.OriginRule;
import com.g123.sfems.domain.catalog.originsource.OriginSource;
import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.EquipmentEnums.PhysicalDigitalType;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.intake.EquipmentIntake;
import com.g123.sfems.domain.school.intake.EquipmentIntakeLine;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.module.catalog.acquisitionmethod.AcquisitionMethodService;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.catalog.originsource.OriginSourceService;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.equipment.EquipmentService;
import com.g123.sfems.module.school.facility.RoomService;
import com.g123.sfems.module.school.intake.EquipmentIntakeLineInput;
import com.g123.sfems.module.school.intake.EquipmentIntakeRepository;
import com.g123.sfems.module.school.intake.EquipmentIntakeRequest;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Report 5.1, sheet createIntake: {@link EquipmentIntakeService#create(EquipmentIntakeRequest)}. */
class CreateIntakeTest {

    static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    static final String LINE = "Dòng 1 (Máy chiếu (hoặc Màn hình hiển thị))";

    // ---- phụ thuộc
    final EquipmentIntakeRepository repository = mock(EquipmentIntakeRepository.class);
    final RowLevelSecurity rowLevel = mock(RowLevelSecurity.class, RETURNS_MOCKS);
    final SchoolService schools = mock(SchoolService.class);
    final RowLevelPrincipalResolver principals = mock(RowLevelPrincipalResolver.class);
    final EquipmentCatalogService catalogs = mock(EquipmentCatalogService.class);
    final RoomService rooms = mock(RoomService.class);
    final OriginSourceService originSources = mock(OriginSourceService.class);
    final AcquisitionMethodService acquisitionMethods = mock(AcquisitionMethodService.class);
    final EquipmentService equipment = mock(EquipmentService.class);
    final VoucherWorkflow workflow = mock(VoucherWorkflow.class);
    final EntityManager entityManager = mock(EntityManager.class);
    final VoucherForms forms = mock(VoucherForms.class);
    final SchoolYearService schoolYears = mock(SchoolYearService.class);
    final VoucherCampus campus = mock(VoucherCampus.class, RETURNS_MOCKS);

    EquipmentIntakeService service;

    // ---- dữ liệu (theo sheet)
    School anNghia;
    School anLac;
    Room room1090;
    Room room1088;
    SchoolYear schoolYear;

    // ---- input mặc định (cột UTCID01)
    IdRef school;
    Long originSource;
    LocalDate documentDate;
    String documentNo;
    Long acquisitionMethod;
    int documentQty;
    int receivedQty;
    String varianceReason;
    Long room;
    FundingSource funding;
    List<String> serials;

    @BeforeEach
    void setUp() {
        service = new EquipmentIntakeService(repository, rowLevel, schools, principals, catalogs, rooms,
                originSources, acquisitionMethods, equipment, workflow, entityManager, forms, schoolYears, campus);

        anNghia = school(1503L, "THPT An Nghĩa");
        anLac = school(1520L, "THPT An Lạc");
        room1090 = room(1090L, "Phòng thiết bị giáo dục", anNghia, true);
        room1088 = room(1088L, "Phòng Tin học 2", anNghia, false);
        schoolYear = new SchoolYear();
        schoolYear.setCode("2026-2027");
        schoolYear.setName("2026-2027");

        EquipmentCatalog projector = new EquipmentCatalog();
        ReflectionTestUtils.setField(projector, "id", 1160L);
        projector.setName("Máy chiếu (hoặc Màn hình hiển thị)");
        projector.setTrackingType(TrackingType.SERIAL);
        projector.setAssetCategory(AssetCategory.FIXED_ASSET);

        when(schools.get(1503L)).thenReturn(anNghia);
        when(catalogs.get(1160L)).thenReturn(projector);
        when(rooms.getAcrossCampuses(1090L)).thenReturn(room1090);
        when(rooms.getAcrossCampuses(1088L)).thenReturn(room1088);
        // Phòng 985 của THPT An Lạc: ngoài phạm vi dữ liệu của cán bộ An Nghĩa.
        when(rooms.getAcrossCampuses(985L)).thenThrow(new ResourceNotFoundException("Room", 985L));
        when(originSources.get(12L)).thenReturn(origin(12L, OriginRule.MUA_NGOAI_KH));
        when(originSources.get(8L)).thenReturn(origin(8L, OriginRule.TANG_TAI_TRO));
        AcquisitionMethod direct = new AcquisitionMethod();
        ReflectionTestUtils.setField(direct, "id", 4L);
        ReflectionTestUtils.setField(direct, "systemKey", "TRUC_TIEP");
        direct.setName("Mua trực tiếp");
        when(acquisitionMethods.get(4L)).thenReturn(direct);
        when(schoolYears.forDate(any())).thenReturn(schoolYear);
        when(campus.pinnedCampus()).thenReturn(null);
        when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        when(equipment.serialHolder(anyLong(), anyString(), isNull())).thenReturn(Optional.empty());

        // Tài khoản 79000786.nghiavn: cán bộ thiết bị THPT An Nghĩa.
        when(principals.current()).thenReturn(Optional.of(
                new RowLevelPrincipal(786L, 1503L, null, null, Set.of("CAN_BO_THIET_BI"), Set.of())));

        school = null;
        originSource = 12L;
        documentDate = LocalDate.of(2026, 11, 20);
        documentNo = "HD-0012/2026";
        acquisitionMethod = null;
        documentQty = 5;
        receivedQty = 5;
        varianceReason = null;
        room = 1090L;
        funding = FundingSource.STATE_BUDGET;
        serials = null;
    }

    // ---- dựng
    static School school(Long id, String name) {
        School s = new School(null, "TRUONG" + id, name);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    static Room room(Long id, String name, School school, boolean active) {
        Room r = new Room();
        ReflectionTestUtils.setField(r, "id", id);
        r.setName(name);
        r.setSchool(school);
        r.setActive(active);
        return r;
    }

    static OriginSource origin(Long id, OriginRule rule) {
        OriginSource o = new OriginSource();
        ReflectionTestUtils.setField(o, "id", id);
        o.setCode(rule.name());
        o.setName(rule.label());
        o.setSystemKey(rule.name());
        return o;
    }

    private EquipmentIntake create() {
        EquipmentIntakeLineInput line = new EquipmentIntakeLineInput(new IdRef(1160L), null,
                PhysicalDigitalType.PHYSICAL, null, documentQty, receivedQty, varianceReason,
                new BigDecimal("12000000"), room == null ? null : new IdRef(room), null, null, null, null, funding,
                null, null, null, null, null, null, null, null, null, null, serials, null, null, null, null, null,
                null, null);
        EquipmentIntakeRequest request = new EquipmentIntakeRequest(school, documentNo, documentDate,
                "Công ty TNHH Thiết bị Giáo dục Hồng Hà", null,
                originSource == null ? null : new IdRef(originSource), null, null,
                acquisitionMethod == null ? null : new IdRef(acquisitionMethod), null, null, List.of(line), null,
                null);
        return service.create(request);
    }

    private void assertRefused(Class<? extends Throwable> type, String message) {
        assertThatThrownBy(this::create).isInstanceOf(type).hasMessage(message);
        verify(repository, never()).persist(any());
    }

    private EquipmentIntake assertDraft() {
        EquipmentIntake saved = create();
        verify(repository).persist(saved);
        assertThat(saved.getStatus()).isEqualTo(VoucherStatus.DRAFT);
        assertThat(saved.getCode()).isNull();
        assertThat(saved.getLines()).hasSize(1);
        return saved;
    }

    private EquipmentIntakeLine line(EquipmentIntake intake) {
        return intake.getLines().get(0);
    }

    // ---- ca kiểm thử
    @Test
    @DisplayName("createIntake UTCID01")
    void utcid01() {
        EquipmentIntake saved = assertDraft();
        assertThat(saved.getIntakeDate()).isEqualTo(TODAY);
        assertThat(saved.getSchoolYear().getName()).isEqualTo("2026-2027");
        assertThat(line(saved).getName()).isEqualTo("Máy chiếu (hoặc Màn hình hiển thị)");
    }

    @Test
    @DisplayName("createIntake UTCID02")
    void utcid02() {
        originSource = null;
        assertRefused(FieldValidationException.class, "Vui lòng chọn nguồn hình thành");
    }

    @Test
    @DisplayName("createIntake UTCID03")
    void utcid03() {
        school = new IdRef(1503L);
        EquipmentIntake saved = assertDraft();
        assertThat(saved.getSchool().getId()).isEqualTo(1503L);
        assertThat(saved.getSchool().getName()).isEqualTo("THPT An Nghĩa");
    }

    @Test
    @DisplayName("createIntake UTCID04")
    void utcid04() {
        receivedQty = 4;
        assertRefused(FieldValidationException.class,
                IntakeActionFixture.sheetMessage("MSG31 " + LINE + ": số thực nhận khác số trên chứng từ, phải ghi lý do chênh lệch"));
    }

    @Test
    @DisplayName("createIntake UTCID05")
    void utcid05() {
        receivedQty = 4;
        varianceReason = "  NCC giao thiếu 1 máy  ";
        EquipmentIntake saved = assertDraft();
        assertThat(line(saved).getVarianceReason()).isEqualTo("NCC giao thiếu 1 máy");
    }

    @Test
    @DisplayName("createIntake UTCID06")
    void utcid06() {
        receivedQty = 0;
        varianceReason = "Hàng chưa về";
        EquipmentIntake saved = assertDraft();
        assertThat(line(saved).getReceivedQuantity()).isZero();
    }

    @Test
    @DisplayName("createIntake UTCID07")
    void utcid07() {
        room = 985L;
        assertRefused(ResourceNotFoundException.class,
                "Không tìm thấy phòng (mã số 985) — có thể đã bị xoá hoặc nằm ngoài phạm vi dữ liệu của bạn");
    }

    @Test
    @DisplayName("createIntake UTCID08")
    void utcid08() {
        room = 1088L;
        assertRefused(FieldValidationException.class,
                LINE + ": phòng Phòng Tin học 2 đã ngừng sử dụng — chọn phòng khác");
    }

    @Test
    @DisplayName("createIntake UTCID09")
    void utcid09() {
        room = null;
        EquipmentIntake saved = assertDraft();
        assertThat(line(saved).getRoom()).isNull();
    }

    @Test
    @DisplayName("createIntake UTCID10")
    void utcid10() {
        originSource = 8L;
        assertRefused(FieldValidationException.class, LINE + ": nguồn kinh phí \"Ngân sách\" không đi với nguồn hình"
                + " thành \"Được tặng, tài trợ\". Chọn một trong: Tài trợ");
    }

    @Test
    @DisplayName("createIntake UTCID11")
    void utcid11() {
        originSource = 8L;
        acquisitionMethod = 4L;
        funding = FundingSource.SPONSORSHIP;
        EquipmentIntake saved = assertDraft();
        assertThat(saved.getAcquisitionMethod()).isNull();
        assertThat(line(saved).getAcquisitionMethod()).isNull();
    }

    @Test
    @DisplayName("createIntake UTCID12")
    void utcid12() {
        documentDate = TODAY.plusDays(1);
        assertRefused(FieldValidationException.class, "Ngày hoá đơn không được sau hôm nay");
    }

    @Test
    @DisplayName("createIntake UTCID13")
    void utcid13() {
        documentDate = TODAY;
        EquipmentIntake saved = assertDraft();
        assertThat(saved.getDocumentDate()).isEqualTo(TODAY);
    }

    @Test
    @DisplayName("createIntake UTCID14")
    void utcid14() {
        documentNo = "HĐ số 12";
        assertRefused(FieldValidationException.class,
                "Số hoá đơn chỉ gồm chữ không dấu, số, dấu / - . và khoảng trắng");
    }

    @Test
    @DisplayName("createIntake UTCID15")
    void utcid15() {
        documentNo = "HD-2026-0000000000000000000001";
        assertThat(documentNo).hasSize(30);
        EquipmentIntake saved = assertDraft();
        assertThat(saved.getDocumentNo()).isEqualTo("HD-2026-0000000000000000000001");
    }

    @Test
    @DisplayName("createIntake UTCID16")
    void utcid16() {
        serials = List.of(" x4yk620001 ", "X4YK620002");
        EquipmentIntake saved = assertDraft();
        assertThat(line(saved).serialList()).containsExactly("X4YK620001", "X4YK620002");
    }

    @Test
    @DisplayName("createIntake UTCID17")
    void utcid17() {
        serials = List.of("X4YK620001", "x4yk620001");
        assertRefused(FieldValidationException.class, LINE + ": số serial X4YK620001 nhập hai lần");
    }

    @Test
    @DisplayName("createIntake UTCID18")
    void utcid18() {
        serials = List.of("X4YK620001", "X4YK620002", "X4YK620003", "X4YK620004", "X4YK620005", "X4YK620006");
        assertRefused(FieldValidationException.class,
                LINE + ": có số serial cho máy thứ 6, nhiều hơn số lượng nhận (5)");
    }

    @Test
    @DisplayName("createIntake UTCID19")
    void utcid19() {
        serials = List.of("X4YK620001", "X4YK620002");
        when(equipment.serialHolder(eq(1503L), eq("X4YK620001"), isNull()))
                .thenReturn(Optional.of("79.D2.00.TB.0001.25"));
        assertRefused(FieldValidationException.class,
                LINE + ": số serial X4YK620001 đã có ở thiết bị 79.D2.00.TB.0001.25");
    }
}
