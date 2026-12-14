package com.g123.sfems.module.school.inventory;

import com.g123.sfems.domain.school.inventory.InventoryCampaign;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Đợt kiểm kê không thuộc một trường nên không có phạm vi dòng, service tự lọc theo cơ quan. */
public interface InventoryCampaignRepository
        extends JpaRepository<InventoryCampaign, Long>, JpaSpecificationExecutor<InventoryCampaign> {

    /** Khoá dòng đợt tới hết giao dịch, để hai người thao tác cùng lúc phải xếp hàng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from InventoryCampaign c where c.id = :id")
    Optional<InventoryCampaign> lockById(@Param("id") Long id);
}
