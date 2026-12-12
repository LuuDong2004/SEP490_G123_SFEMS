package com.g123.sfems.module.school.procurement;

import static com.g123.sfems.module.school.procurement.ProcurementFixtures.NTMK;
import static com.g123.sfems.module.school.procurement.ProcurementFixtures.SO_HCM;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.module.catalog.equipmentcatalog.EquipmentCatalogService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.intake.EquipmentIntakeService;
import com.g123.sfems.module.school.voucher.VoucherCampus;
import com.g123.sfems.module.school.voucher.VoucherDates;
import com.g123.sfems.module.school.voucher.VoucherForms;
import com.g123.sfems.module.school.voucher.VoucherServiceDeps;
import com.g123.sfems.module.school.voucher.VoucherWorkflow;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Mock chung cho các test của {@link PurchaseProposalService}. Trường của đề xuất: THPT Nguyễn Thị Minh Khai (101),
 * thuộc Sở GD&ĐT TP.HCM (1). Định mức: đang có 3, định mức 10.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
abstract class PurchaseProposalServiceTestBase {

    @Mock RowLevelSecurity rowLevel;
    @Mock VoucherWorkflow workflow;
    @Mock SchoolService schools;
    @Mock RowLevelPrincipalResolver principals;
    @Mock EntityManager entityManager;
    @Mock VoucherForms forms;
    @Mock VoucherCampus campus;
    @Mock PurchaseProposalRepository repository;
    @Mock EquipmentCatalogService catalogs;
    @Mock AdequacyService adequacy;
    @Mock EquipmentIntakeService intakes;

    PurchaseProposalService service;
    School school;

    /** Ngày hệ thống cố định 23/11/2026 để kết quả không đổi theo ngày chạy test. */
    MockedStatic<VoucherDates> clock;

    @BeforeEach
    void baseSetUp() {
        clock = mockStatic(VoucherDates.class, CALLS_REAL_METHODS);
        clock.when(VoucherDates::today).thenReturn(ProcurementFixtures.HOM_NAY);
        VoucherServiceDeps deps = new VoucherServiceDeps(rowLevel, workflow, schools, principals, entityManager,
                forms, campus);
        service = spy(new PurchaseProposalService(deps, repository, catalogs, adequacy, intakes));
        school = ProcurementFixtures.school(NTMK, SO_HCM);
        when(schools.get(NTMK)).thenReturn(school);
        when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        when(adequacy.snapshot(anyLong(), anyLong())).thenReturn(new AdequacyService.Snapshot(3, 10));
    }

    @AfterEach
    void closeClock() {
        clock.close();
    }
}
