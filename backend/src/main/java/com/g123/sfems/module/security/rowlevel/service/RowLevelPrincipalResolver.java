package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.module.security.auth.service.AuthorityCache;
import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Dựng {@link RowLevelPrincipal} cho yêu cầu đang chạy, lấy từ bộ nhớ đệm quyền nên không tốn câu SQL.
 *
 * <p>Dùng {@link ObjectProvider} để cắt vòng phụ thuộc khi khởi tạo: AuthorityCache cần UserService, UserService đọc trường
 * và cơ quan quản lý qua RowLevelSecurity, RowLevelSecurity cần lớp này, lớp này cần AuthorizationService và AuthorityCache.
 */
@Component
public class RowLevelPrincipalResolver {

    private final ObjectProvider<AuthorizationService> authorizationService;

    public RowLevelPrincipalResolver(ObjectProvider<AuthorizationService> authorizationService) {
        this.authorizationService = authorizationService;
    }

    /**
     * Người đang gọi, rỗng khi không có ai: lúc khởi động, việc chạy theo lịch, lúc đăng nhập. Khi đó
     * {@code RowLevelSecurity} không giới hạn dòng.
     */
    public Optional<RowLevelPrincipal> current() {
        return CurrentUser.id().flatMap(this::forUser);
    }

    /** Theo id tài khoản, cho {@code /explain}, {@code /simulate} và kênh đẩy quyền. */
    public Optional<RowLevelPrincipal> forUser(long userId) {
        return authorizationService.getObject().entryOf(userId)
                .map(entry -> toPrincipal(userId, entry));
    }

    private RowLevelPrincipal toPrincipal(long userId, AuthorityCache.Entry entry) {
        return new RowLevelPrincipal(
                userId,
                entry.schoolId(),
                entry.managingBodyId(),
                entry.campusId(),
                Set.copyOf(entry.roles()),
                entry.roleIds());
    }
}
