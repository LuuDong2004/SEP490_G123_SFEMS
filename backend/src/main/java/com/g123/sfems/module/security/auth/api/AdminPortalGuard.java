package com.g123.sfems.module.security.auth.api;

import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.auth.service.AuthorityCache;
import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.web.portal.Portal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Chặn cổng quản trị theo IP và theo lớp xác thực thứ hai. Chạy sau bước xác thực token.
 * <ul>
 *   <li>IP được phép ({@code app.portal.admin-allowed-ips}) áp cho {@code /api/admin/**} và mọi yêu cầu mang token
 *       SYSTEM, kể cả đường {@code /api/**} không có tiền tố cổng, nếu không thì đường đó thành lối vòng.</li>
 *   <li>Khi bật {@code app.portal.admin-mfa-required}, tài khoản SYSTEM chưa bật xác thực qua email chỉ gọi được
 *       {@code /api/auth/**}, còn lại trả 403.</li>
 * </ul>
 * Không phải bean: {@code SecurityConfig} tự tạo để Spring Boot không đăng ký thêm một lần làm bộ lọc servlet.
 */
public class AdminPortalGuard extends OncePerRequestFilter {

    private static final String ADMIN_PREFIX = "/api/" + Portal.ADMIN.prefix() + "/";
    private static final String AUTH_PREFIX = "/api/auth/";
    private static final String LOGOUT = "/api/auth/logout";

    private final AdminPortalPolicy policy;
    private final AuthorizationService authorization;

    public AdminPortalGuard(AdminPortalPolicy policy, AuthorizationService authorization) {
        this.policy = policy;
        this.authorization = authorization;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/") || LOGOUT.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean system = CurrentUser.userType().filter(type -> type == UserType.SYSTEM).isPresent();
        boolean adminPath = path.startsWith(ADMIN_PREFIX);

        if ((system || adminPath) && !policy.ipAllowed(request.getRemoteAddr())) {
            throw AdminAccessDeniedException.ip();
        }
        if (system && policy.mfaRequired() && !path.startsWith(AUTH_PREFIX) && !hasSecondFactor()) {
            throw AdminAccessDeniedException.mfa();
        }
        chain.doFilter(request, response);
    }

    /** Đọc từ bộ nhớ đệm quyền. Không có tài khoản thì coi như chưa bật. */
    private boolean hasSecondFactor() {
        return CurrentUser.id().flatMap(authorization::entryOf).map(AuthorityCache.Entry::secondFactor).orElse(false);
    }
}
