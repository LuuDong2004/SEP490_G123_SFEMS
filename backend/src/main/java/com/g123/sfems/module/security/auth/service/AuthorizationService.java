package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.module.security.token.service.RefreshTokenService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Optional;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;

/**
 * Đổi danh tính trong access token thành danh sách quyền cho {@code @PreAuthorize}.
 * Quyền đọc từ {@link AuthorityCache}, không nằm trong token, nên thu hồi quyền có hiệu lực ngay ở yêu cầu kế tiếp.
 */
@Service
public class AuthorizationService {

    private final AuthorityCache cache;
    private final RefreshTokenService sessions;

    public AuthorizationService(AuthorityCache cache, RefreshTokenService sessions) {
        this.cache = cache;
        this.sessions = sessions;
    }

    /**
     * Quyền hiện tại của tài khoản: mã quyền giữ nguyên, mã vai thêm tiền tố {@code ROLE_}.
     *
     * @param subject claim {@code sub} của token, là id người dùng
     * @throws InvalidBearerTokenException tài khoản đã bị xoá hoặc khoá. Trả 401 để client bỏ token
     */
    public Collection<GrantedAuthority> authoritiesOf(String subject) {
        return authoritiesOf(subject, null);
    }

    /**
     * Như trên, và từ chối access token cấp trước lần đổi mật khẩu gần nhất để cắt ngay phiên của kẻ lấy được mật khẩu.
     * {@code iat} chỉ tới giây nên mốc đổi mật khẩu cũng cắt về giây, nhờ vậy token cấp ngay lúc đổi vẫn dùng được.
     * Mốc đọc từ bộ nhớ đệm nên node khác có thể chậm tối đa 60 giây.
     */
    public Collection<GrantedAuthority> authoritiesOf(String subject, Instant issuedAt) {
        return authoritiesOf(subject, issuedAt, null);
    }

    /**
     * Như trên, và từ chối token thuộc phiên ({@code sid}) đã đóng: đăng xuất, bị đăng xuất từ máy khác, tài khoản bị khoá.
     * Xem {@link RefreshTokenService#isSessionOpen}.
     */
    public Collection<GrantedAuthority> authoritiesOf(String subject, Instant issuedAt, String sessionId) {
        if (!sessions.isSessionOpen(sessionId, Instant.now())) {
            throw new InvalidBearerTokenException("Phiên đăng nhập đã kết thúc — hãy đăng nhập lại");
        }
        AuthorityCache.Entry entry = cache.get(parse(subject))
                .orElseThrow(() -> new InvalidBearerTokenException("This account no longer exists"));

        if (!entry.canSignIn()) {
            // Kiểm ở từng yêu cầu để tài khoản vừa bị khoá mất quyền ngay, không đợi token hết hạn.
            throw new InvalidBearerTokenException("This account is no longer active");
        }
        if (issuedAt != null && entry.passwordChangedAt() != null
                && issuedAt.isBefore(entry.passwordChangedAt().truncatedTo(ChronoUnit.SECONDS))) {
            throw new InvalidBearerTokenException("Mật khẩu đã đổi — hãy đăng nhập lại");
        }
        return entry.authorities();
    }

    /**
     * Dấu phiên bản quyền cho header {@code X-Auth-Version}.
     *
     * @see AuthorityCache#versionFor(long)
     */
    public String versionOf(long userId) {
        return cache.versionFor(userId);
    }

    /** Toàn bộ quyền của một tài khoản, lấy từ bộ nhớ đệm. */
    public Optional<AuthorityCache.Entry> entryOf(long userId) {
        return cache.get(userId);
    }

    /**
     * Tài khoản hiện có quyền này không. Dùng cho từng tin gửi qua WebSocket, vì kết nối có thể đã mở từ nhiều giờ trước.
     * Tài khoản bị khoá, bị xoá hoặc không có thì trả {@code false}, không ném lỗi.
     */
    public boolean has(long userId, String permission) {
        return cache.get(userId)
                .filter(AuthorityCache.Entry::canSignIn)
                .filter(entry -> entry.authorities().stream()
                        .anyMatch(granted -> permission.equals(granted.getAuthority())))
                .isPresent();
    }

    private static long parse(String subject) {
        try {
            return Long.parseLong(subject);
        } catch (NumberFormatException e) {
            // Chữ ký đúng mà subject không phải id người dùng: token không do ứng dụng này cấp.
            throw new InvalidBearerTokenException("Malformed access token");
        }
    }
}
