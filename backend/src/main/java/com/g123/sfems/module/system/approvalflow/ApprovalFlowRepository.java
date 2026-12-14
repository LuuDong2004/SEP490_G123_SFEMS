package com.g123.sfems.module.system.approvalflow;

import com.g123.sfems.domain.system.approvalflow.ApprovalFlow;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập cấu hình luồng phê duyệt. Cấu hình dùng chung toàn hệ thống nên không qua phạm vi dòng. */
public interface ApprovalFlowRepository extends JpaRepository<ApprovalFlow, Long> {

    Optional<ApprovalFlow> findByResource(String resource);
}
