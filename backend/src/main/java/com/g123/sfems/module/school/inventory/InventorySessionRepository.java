package com.g123.sfems.module.school.inventory;

import com.g123.sfems.domain.school.inventory.InventorySession;
import com.g123.sfems.domain.school.voucher.VoucherStatus;
import com.g123.sfems.shared.data.SecuredRepository;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập phiếu kiểm kê, đọc và ghi theo phạm vi dữ liệu của người gọi. */
public interface InventorySessionRepository extends SecuredRepository<InventorySession, Long> {

    /**
     * Phiếu còn hiệu lực của MỘT trường cho MỘT đợt của cấp trên. Cố ý không qua phạm vi dòng: đây là
     * phép kiểm trùng trước khi lập phiếu, phải thấy cả phiếu người gọi không đọc được.
     */
    @Query("""
            select s from InventorySession s
            where s.school.id = :schoolId and s.campaign.id = :campaignId and s.status not in :dead
            order by s.id""")
    List<InventorySession> findLiveForCampaign(@Param("schoolId") Long schoolId, @Param("campaignId") Long campaignId,
            @Param("dead") Collection<VoucherStatus> dead);
}
