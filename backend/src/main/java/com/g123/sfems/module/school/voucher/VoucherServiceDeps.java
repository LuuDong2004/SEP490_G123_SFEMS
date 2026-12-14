package com.g123.sfems.module.school.voucher;

import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/** Các bean mà service phiếu nào cũng cần, gom lại để constructor của lớp con ngắn hơn. */
@Component
public record VoucherServiceDeps(
        RowLevelSecurity rowLevel,
        VoucherWorkflow workflow,
        SchoolService schools,
        RowLevelPrincipalResolver principals,
        EntityManager entityManager,
        VoucherForms forms,
        VoucherCampus campus) {
}
