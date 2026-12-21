package com.g123.sfems.module.organization.school.security;

import com.g123.sfems.module.organization.school.service.ManagedSchoolsCache;
import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import org.springframework.stereotype.Component;

/**
 * Khoá ngữ cảnh {@code user.managedSchoolIds}: các trường do cơ quan của tài khoản quản lý. Nhờ nó, chính sách
 * {@code school.id in user.managedSchoolIds} dùng được cho mọi bảng có cột {@code school_id}.
 * Tài khoản không thuộc cơ quan nào nhận tập rỗng, tức không thấy dòng nào.
 */
@Component
public class ManagedSchoolsContext implements RowLevelContextProvider {

    private final ManagedSchoolsCache cache;

    public ManagedSchoolsContext(ManagedSchoolsCache cache) {
        this.cache = cache;
    }

    @Override
    public String key() {
        return "user.managedSchoolIds";
    }

    @Override
    public Class<?> type() {
        return Long.class;
    }

    @Override
    public boolean isCollection() {
        return true;
    }

    @Override
    public Object resolve(RowLevelPrincipal principal) {
        return cache.schoolsOf(principal.managingBodyId());
    }
}
