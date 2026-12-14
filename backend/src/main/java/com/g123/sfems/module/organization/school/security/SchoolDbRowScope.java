package com.g123.sfems.module.organization.school.security;

import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.shared.data.rls.DbRowScope;
import com.g123.sfems.shared.data.rls.DbRowScopeSource;
import com.g123.sfems.shared.security.CurrentUser;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Phạm vi trường cho row-level security của PostgreSQL, lấy từ {@link VisibleSchools} để khớp với tầng ứng dụng.
 * Không có người đăng nhập thì cho qua. Quản trị viên xem được mọi trường, việc ghi bị chặn ở cổng Admin và mã quyền.
 */
@Component
public class SchoolDbRowScope implements DbRowScopeSource {

    private final VisibleSchools visibleSchools;

    public SchoolDbRowScope(VisibleSchools visibleSchools) {
        this.visibleSchools = visibleSchools;
    }

    @Override
    public DbRowScope current() {
        if (CurrentUser.id().isEmpty()) {
            return DbRowScope.bypass();
        }
        Set<Long> ids = visibleSchools.current();
        return ids == null ? DbRowScope.all() : DbRowScope.schools(ids);
    }
}
