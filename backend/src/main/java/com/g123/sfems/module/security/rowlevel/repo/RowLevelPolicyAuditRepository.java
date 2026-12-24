package com.g123.sfems.module.security.rowlevel.repo;

import com.g123.sfems.domain.security.rowlevel.RowLevelPolicyAudit;
import org.springframework.data.jpa.repository.JpaRepository;

/** Nhật ký thay đổi chính sách phạm vi dòng. Chỉ thêm, không sửa, không xoá. Dòng nhật ký còn lại sau khi chính sách bị xoá. */
public interface RowLevelPolicyAuditRepository extends JpaRepository<RowLevelPolicyAudit, Long> {
}
