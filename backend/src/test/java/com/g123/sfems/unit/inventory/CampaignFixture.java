package com.g123.sfems.unit.inventory;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import com.g123.sfems.module.catalog.schoolyear.SchoolYearService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.module.school.inventory.InventoryCampaignRepository;
import com.g123.sfems.module.school.inventory.InventoryCampaignService;
import com.g123.sfems.module.school.inventory.InventorySessionRepository;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.notification.service.NotificationService;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.mockito.Answers;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

/** Mock chung cho InventoryCampaignService, JdbcTemplate trả lời theo câu SQL nên không cần CSDL. */
abstract class CampaignFixture {

    static final String TITLE = "Kiểm kê toàn địa bàn năm học 2026-2027";
    static final String NOT_FOUND_20 =
            "Không tìm thấy đợt kiểm kê (mã số 20) — có thể đã bị xoá hoặc nằm ngoài phạm vi dữ liệu của bạn";

    InventoryCampaignRepository repository = mock(InventoryCampaignRepository.class);
    InventorySessionRepository sessions = mock(InventorySessionRepository.class);
    RowLevelPrincipalResolver principals = mock(RowLevelPrincipalResolver.class);
    DepartmentOfEducationService bodies = mock(DepartmentOfEducationService.class);
    ManagedSchoolsCache managedSchools = mock(ManagedSchoolsCache.class);
    RowLevelSecurity rowLevel = mock(RowLevelSecurity.class);
    ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    VoucherCampus campus = mock(VoucherCampus.class);
    SchoolYearService schoolYears = mock(SchoolYearService.class);
    NotificationService notifications = mock(NotificationService.class);

    /** Số đợt khác cùng ngày hiệu lực mà CSDL đếm được. */
    int twins = 0;
    Long author = 130L;
    List<Long> leaders = new ArrayList<>(List.of(129L));
    List<Long> yearIds = new ArrayList<>(List.of(4L));

    JdbcTemplate jdbc = mock(JdbcTemplate.class, inv -> {
        String m = inv.getMethod().getName();
        Object a0 = inv.getArguments().length > 0 ? inv.getArgument(0) : null;
        String sql = a0 instanceof String s ? s : "";
        if (m.equals("queryForObject") && sql.contains("cutoff_date = ?")) return twins;
        if (m.equals("queryForObject") && sql.contains("created_by_id")) return author;
        if (m.equals("queryForObject") && sql.contains("inventory_sessions")) return 0;
        if (m.equals("queryForList") && sql.contains("inventory_campaigns:approve")) return leaders;
        if (m.equals("query") && sql.contains("start_date <= ?")) return yearIds;
        if (m.equals("query") && sql.contains("start_date > ?")) return List.of(LocalDate.of(2027, 9, 5));
        return Answers.RETURNS_DEFAULTS.answer(inv);
    });

    InventoryCampaignService service = new InventoryCampaignService(repository, sessions, principals, bodies,
            managedSchools, rowLevel, jdbc, publisher, campus, schoolYears, notifications);

    DepartmentOfEducation so = make(DepartmentOfEducation.class);
    SchoolYear year = new SchoolYear();

    @SuppressWarnings("unchecked")
    CampaignFixture() {
        set(so, "id", 1L);
        so.setName("Sở GD&ĐT TP.HCM");
        so.setType(ManagingBodyType.SO);
        set(year, "id", 4L);
        set(year, "name", "Năm học 2026-2027");
        year.setStartDate(LocalDate.of(2026, 9, 5));
        when(bodies.get(1L)).thenReturn(so);
        when(schoolYears.get(4L)).thenReturn(year);
        when(rowLevel.asSystem(anyString(), any(Supplier.class)))
                .thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
        when(repository.save(any(InventoryCampaign.class))).thenAnswer(i -> i.getArgument(0));
        when(managedSchools.isCityBody(1L)).thenReturn(true);
    }

    /** Đăng nhập bằng tài khoản của Sở. */
    void loginSo(long userId) {
        login(new RowLevelPrincipal(userId, null, 1L, null, Set.of("SO_STAFF"), Set.of()));
    }

    void loginAdmin() {
        login(new RowLevelPrincipal(1L, null, null, null, Set.of("ADMIN"), Set.of()));
    }

    void loginSchool(long userId, long schoolId) {
        login(new RowLevelPrincipal(userId, schoolId, null, null, Set.of("SCHOOL_STAFF"), Set.of()));
    }

    void login(RowLevelPrincipal p) {
        when(principals.current()).thenReturn(Optional.of(p));
    }

    /** Đợt 20 của Sở, hiệu lực 26/11/2026, hạn nộp 31/12/2026. Repository chỉ trả về khi {@code visible}. */
    @SuppressWarnings("unchecked")
    InventoryCampaign campaign(InventoryCampaign.Status status, boolean visible) {
        InventoryCampaign c = new InventoryCampaign();
        set(c, "id", 20L);
        c.setManagingBody(so);
        c.setTitle(TITLE);
        c.setDocumentNo("4125/SGDĐT-KHTC");
        c.setCutoffDate(LocalDate.of(2026, 11, 26));
        c.setDeadline(LocalDate.of(2026, 12, 31));
        c.setSchoolYear(year);
        c.setStatus(status);
        when(repository.findOne(any(Specification.class))).thenReturn(visible ? Optional.of(c) : Optional.empty());
        return c;
    }

    @SuppressWarnings("unchecked")
    void noCampaign() {
        when(repository.findOne(any(Specification.class))).thenReturn(Optional.empty());
    }

    static <T> T make(Class<T> type) {
        try {
            var c = type.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void set(Object target, String name, Object value) {
        for (Class<?> k = target.getClass(); k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                // Không có ở lớp này thì tìm tiếp ở lớp cha.
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalArgumentException("Không có trường " + name);
    }
}
