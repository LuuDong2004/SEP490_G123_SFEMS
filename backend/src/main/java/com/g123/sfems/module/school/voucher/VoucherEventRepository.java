package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.school.voucher.VoucherEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Lịch sử duyệt không có phạm vi dòng riêng, nơi gọi phải kiểm quyền đọc phiếu trước. */
public interface VoucherEventRepository extends JpaRepository<VoucherEvent, Long> {

    List<VoucherEvent> findByResourceAndVoucherIdOrderByCreatedAtAscIdAsc(String resource, Long voucherId);

    boolean existsByResourceAndVoucherId(String resource, Long voucherId);
}
