package com.g123.sfems.module.school.procurement;

import com.g123.sfems.domain.school.procurement.ProcurementPlan;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Kế hoạch không thuộc một trường nên không có phạm vi dòng, service tự lọc. */
public interface ProcurementPlanRepository
        extends JpaRepository<ProcurementPlan, Long>, JpaSpecificationExecutor<ProcurementPlan> {

    /** Khoá dòng kế hoạch tới hết giao dịch, để hai người thao tác cùng lúc phải xếp hàng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProcurementPlan p where p.id = :id")
    Optional<ProcurementPlan> lockById(@Param("id") Long id);
}
