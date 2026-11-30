package com.g123.sfems.module.school.procurement;

import com.g123.sfems.domain.school.procurement.PurchaseProposal;
import com.g123.sfems.shared.data.SecuredRepository;

/** Truy cập đề xuất mua sắm, đọc và ghi theo phạm vi dữ liệu của người gọi. */
public interface PurchaseProposalRepository extends SecuredRepository<PurchaseProposal, Long> {
}
