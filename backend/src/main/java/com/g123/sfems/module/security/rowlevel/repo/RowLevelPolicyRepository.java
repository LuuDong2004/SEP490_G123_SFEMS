package com.g123.sfems.module.security.rowlevel.repo;

import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập bảng chính sách. Bảng này không tự chịu phạm vi dòng, chỉ chặn bằng mã quyền {@code row_level_policies:*}. */
public interface RowLevelPolicyRepository
        extends JpaRepository<RowLevelPolicy, Long>, JpaSpecificationExecutor<RowLevelPolicy> {
}
