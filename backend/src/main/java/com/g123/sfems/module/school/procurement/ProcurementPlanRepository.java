package com.g123.sfems.module.school.procurement;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Kế hoạch không thuộc một trường nên không có phạm vi dòng, service tự lọc. */
public interface ProcurementPlanRepository
        extends JpaRepository<ProcurementPlan, Long>, JpaSpecificationExecutor<ProcurementPlan> {
}
