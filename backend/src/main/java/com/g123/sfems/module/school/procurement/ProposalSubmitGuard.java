package com.g123.sfems.module.school.procurement;

/** Kiểm thêm khi trình đề xuất mua sắm, dành cho phân hệ khác cài. Hiện chưa có lớp nào cài. */
public interface ProposalSubmitGuard {

    void beforeSubmit(Long proposalId, Long schoolId);
}
