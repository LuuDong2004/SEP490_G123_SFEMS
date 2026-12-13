package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.auth.api.dto.AuthoritiesResponse;
import com.g123.sfems.module.security.auth.api.dto.ChangePasswordRequest;
import com.g123.sfems.module.security.auth.api.dto.CurrentUserResponse;
import com.g123.sfems.module.security.auth.api.dto.LoginRequest;
import com.g123.sfems.module.security.auth.api.dto.TokenResponse;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.g123.sfems.domain.security.token.RefreshToken;
import com.g123.sfems.module.security.token.service.RefreshTokenService;
import com.g123.sfems.module.security.token.service.RefreshTokenService.Client;
import com.g123.sfems.module.security.token.service.RefreshTokenService.Session;
import com.g123.sfems.module.security.token.service.RefreshTokenService.SessionView;
import com.g123.sfems.module.security.user.service.EmailMfaService;
import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.security.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Signing in, renewing and signing out.
 *
 * <p>The pair of tokens it hands out divide the work deliberately. The access
 * token is short-lived and says only who the caller is, so it stays the same
 * size however large the permission model grows. The refresh token is
 * long-lived, opaque and recorded, which is what makes ending a session
 * possible at all. Neither property is achievable in one token.
 *
 * <p>Neither token says what the caller may do. That is answered separately, by
 * {@link #authorities()} for the UI and by {@code AuthorizationService} for the
 * API itself.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    /**
     * Hash of nothing in particular, used to keep a failed sign-in as slow as a
     * successful one.
     *
     * <p>Without it, an unknown username returns immediately while a known one
     * pays for a BCrypt comparison first — a difference large enough to time
     * from across a network, which turns the login form into a way to enumerate
     * accounts. Verifying against this dummy hash spends the same work either
     * way.
     */
    private static final String DUMMY_HASH =
            "$2a$10$ff7CTQvwMv0Szb.qGXF3zeMUkV8Jjta52A6kYzGDeZY4YE2pyd.YS";

    /** The same answer for every way of failing, for the same reason. */
    private static final String INVALID_CREDENTIALS = "Sai tên đăng nhập hoặc mật khẩu";

    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    // Answers "what may this account do" from memory. Reading it here rather
    // than from the User row is what stops /auth/permissions resolving the same
    // account twice — once in the converter that authenticated the request, and
    // once again to build the reply.
    private final AuthorizationService authorizationService;

    private final EmailMfaService emailMfa;
    private final LoginGuard loginGuard;
    private final UnknownLoginGuard unknownLogins;

    // Which resources this account is genuinely narrowed on, so that an empty
    // list can say why it is empty rather than looking like a system with no
    // data in it. Answered from the policy cache, so it costs no query either.
    private final RowLevelSecurity rowLevel;

    // Giao dịch NGẮN cuối lần đăng nhập (xoá bộ đếm sai, ghi lần đăng nhập, cấp token) — xem login().
    private final TransactionTemplate tx;

    // Cổng Admin cách ly: khu đăng nhập, IP được phép, bắt buộc lớp thứ hai (docs/kien-truc/11).
    private final AdminPortalPolicy adminPortal;

    public AuthService(UserService userService,
                       RefreshTokenService refreshTokenService,
                       JwtService jwtService,
                       PasswordEncoder passwordEncoder,
                       AuthorizationService authorizationService,
                       RowLevelSecurity rowLevel,
                       EmailMfaService emailMfa,
                       LoginGuard loginGuard,
                       UnknownLoginGuard unknownLogins,
                       PlatformTransactionManager transactionManager,
                       AdminPortalPolicy adminPortal) {
        this.unknownLogins = unknownLogins;
        this.tx = new TransactionTemplate(transactionManager);
        this.adminPortal = adminPortal;
        this.emailMfa = emailMfa;
        this.loginGuard = loginGuard;
        this.userService = userService;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.authorizationService = authorizationService;
        this.rowLevel = rowLevel;
    }

    /**
     * Verifies credentials and opens a session.
     *
     * @throws BadCredentialsException on a wrong username, a wrong password or
     *                                 an account that is not active — the same
     *                                 exception and the same message for all
     *                                 three, so that a failed attempt reveals
     *                                 nothing about which accounts exist
     *
     * <p>KHÔNG chạy trong một giao dịch bao ngoài: so BCrypt (~100 ms) và gửi mã qua email (SMTP, có khi vài
     * giây) không được giữ kết nối CSDL. Mỗi bước đọc / ghi tự mở giao dịch ngắn của nó — lần sai mật khẩu, lần
     * sai mã vốn đã ở giao dịch riêng ({@code REQUIRES_NEW}), nay không còn phải mượn kết nối THỨ HAI trong lúc
     * giữ kết nối thứ nhất (đợt đăng nhập buổi sáng từng có thể khoá chéo cả pool).
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TokenResponse login(LoginRequest request, Client client) {
        // Khu quản trị chỉ mở cho máy trong danh sách IP được phép — hỏi trước cả mật khẩu.
        if (request.adminArea() && !adminPortal.ipAllowed(client.ip())) {
            throw AdminAccessDeniedException.ip();
        }
        // Màn /login chung nhận MỌI loại tài khoản (kể cả quản trị — người dùng không phải nhớ /admin/login); đăng nhập
        // xong giao diện tự vào cổng của loại. Quản trị vẫn bị chặn theo IP (sau mật khẩu, ngay dưới) và bắt buộc xác thực qua email.
        // Màn /admin/login chỉ nhận quản trị: tài khoản khác coi như KHÔNG CÓ ở đó — cùng câu, cùng thời gian so BCrypt,
        // không đếm vào khoá tạm.
        Optional<User> found = userService.findForAuthentication(request.username())
                .filter(candidate -> inArea(candidate, request));
        // Tài khoản có bộ đếm khoá tạm ở CSDL. Tên không có (hoặc không hoạt động, sai khu) đếm ở UnknownLoginGuard
        // để nhận đúng chuỗi câu báo đó — khác nhau là dò được tên nào tồn tại.
        Optional<User> guarded = found.filter(User::canSignIn);
        Instant now = Instant.now();

        // Đang khoá tạm (sai mật khẩu 5 lần): từ chối trước khi so mật khẩu, kể cả mật khẩu đúng.
        if (guarded.isPresent()) {
            loginGuard.requireNotLocked(guarded.get(), now);
        } else {
            unknownLogins.requireNotLocked(request.username(), now);
        }

        String hash = found.map(User::getPasswordHash).orElse(DUMMY_HASH);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);

        if (guarded.isPresent() && !passwordMatches) {
            // Đếm trong giao dịch riêng; lần thứ 5 thì khoá 15 phút và câu báo nói rõ điều đó.
            loginGuard.recordFailure(guarded.get().getId(), INVALID_CREDENTIALS);
        }
        if (guarded.isEmpty() && (found.isEmpty() || !passwordMatches)) {
            unknownLogins.recordFailure(request.username(), INVALID_CREDENTIALS, now);
        }
        User user = found
                .filter(candidate -> passwordMatches)
                .filter(User::canSignIn)
                .orElseThrow(() -> new BadCredentialsException(INVALID_CREDENTIALS));

        // IP riêng của từng quản trị (user_systems.allowed_ips) — hỏi sau mật khẩu, vì danh sách gắn với người.
        if (!adminPortal.ipAllowed(user, client.ip()) && user.getUserType() == UserType.SYSTEM) {
            throw AdminAccessDeniedException.ip();
        }

        // Mã qua email hỏi SAU mật khẩu: một người không biết mật khẩu không được
        // biết tài khoản này có bật xác thực qua email hay không.
        boolean noCode = request.code() == null || request.code().isBlank();
        if (user.isMfaEmail()) {
            // Chưa có mã thì gửi mã rồi báo màn hình hiện ô nhập.
            if (noCode) {
                emailMfa.sendForLogin(user.getId());
            }
            emailMfa.verifyForLogin(user.getId(), request.code());
        }

        // Đọc LẠI tài khoản trong giao dịch cuối, không lưu bản `user` ở trên: bản đó đã tách khỏi phiên từ lúc
        // đọc, và lưu nó (merge) ghi đè lên những gì các bước mã xác thực vừa ghi — mã email vừa dùng sống lại.
        Long userId = user.getId();
        return tx.execute(status -> {
            User fresh = userService.get(userId);
            loginGuard.recordSuccess(fresh);
            userService.recordLogin(fresh, now);
            return issue(fresh, now, Session.open(now), client);
        });
    }

    /**
     * Exchanges a refresh token for a new pair.
     *
     * <p>Re-reads the account rather than trusting the old token's claims, so a
     * role change or a disabled account takes effect on the next refresh
     * instead of surviving as long as the session does.
     */
    // Từ chối (401) vẫn commit: token bị dùng lại thì cả phiên bị đóng trong CHÍNH giao dịch này — đóng ở một giao
    // dịch riêng là giữ một kết nối để chờ kết nối thứ hai, vài chục yêu cầu song song là cạn pool.
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public TokenResponse refresh(String refreshToken, Client client) {
        Instant now = Instant.now();
        RefreshToken used = refreshTokenService.consume(refreshToken, now);
        User user = used.getUser();
        if (user.getUserType() == UserType.SYSTEM && !adminPortal.ipAllowed(user, client.ip())) {
            // Lùi giao dịch: token không bị đốt, máy được phép vẫn làm mới tiếp được.
            throw AdminAccessDeniedException.ip();
        }

        if (!user.canSignIn()) {
            // The account was disabled while the session was open. Consuming
            // the token above already burned it, so this ends the session.
            throw new BadCredentialsException("Tài khoản này đã bị khoá");
        }
        // Đi tiếp CÙNG phiên: token mới của lần làm mới vẫn là phiên đã mở lúc đăng nhập.
        return issue(user, now, new Session(used.getSessionId(), used.getSessionStartedAt()), client);
    }

    /**
     * Ends one session.
     *
     * <p>Never fails, whatever it is handed: signing out has to work from a
     * client whose token is already expired, already revoked, or simply
     * garbage. Reporting an error would only leave the UI unsure whether it may
     * clear its stored tokens — and it may, always.
     */
    @Transactional
    /** Trả id tài khoản vừa đăng xuất (rỗng nếu token không có / đã hỏng) — cho nhật ký hoạt động. */
    public Long logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            return refreshTokenService.revoke(refreshToken, Instant.now());
        }
        return null;
    }

    /** The signed-in identity, re-read from the database rather than from the token. */
    public CurrentUserResponse me() {
        return CurrentUserResponse.from(currentUser(), adminPortal);
    }

    /**
     * The roles and permission codes the caller currently holds.
     *
     * <p>The client asks for this once it has a token, instead of unpacking it
     * from one: the token carries no permissions any more, so this is where the
     * UI first learns what to offer. After that it is told — over the live
     * channel, or by the {@code X-Auth-Version} stamp on any response — and only
     * comes back here when it has nothing cached.
     *
     * <p>Answered from {@link AuthorityCache}, so it reflects a role changed a
     * second ago without costing a query.
     */
    public AuthoritiesResponse authorities() {
        Long id = CurrentUser.id().orElseThrow(() -> new BadCredentialsException("Chưa đăng nhập"));
        return authorizationService.entryOf(id)
                .map(entry -> AuthoritiesResponse.from(entry, rowLevel.scopedResourcesFor(id)))
                .orElseThrow(() -> new BadCredentialsException("Tài khoản này không còn tồn tại"));
    }

    /**
     * Changes the signed-in user's own password and issues a fresh pair.
     *
     * <p>Every other session under the account ends. Handing back a new pair
     * here is what stops that from signing out the person who just made the
     * change.
     */
    @Transactional
    public TokenResponse changePassword(ChangePasswordRequest request, Client client) {
        User user = currentUser();
        // Lấy mốc mở phiên TRƯỚC khi đổi (đổi xong mọi token đã thu hồi): hạn phiên tối đa của quản trị vẫn tính từ
        // lúc đăng nhập.
        Instant startedAt = startOfCurrentSession(user.getId());
        User updated = userService.changeOwnPassword(
                user.getId(), request.currentPassword(), request.newPassword());
        Instant now = Instant.now();
        // Phiên này đi tiếp dưới mã phiên MỚI: đổi mật khẩu đóng mọi mã phiên cũ, kể cả mã đang dùng (sổ phiên ở Redis
        // ghi "đã đóng" và không cho mở lại), nên giữ mã cũ là access token mới bị 401 ngay (D-001).
        return issue(updated, now, new Session(Session.open(now).id(), startedAt == null ? now : startedAt), client);
    }

    /** Các phiên đang mở của chính mình; phiên của request này được đánh dấu. */
    @Transactional(readOnly = true)
    public List<MySession> mySessions() {
        Long id = currentUser().getId();
        String current = CurrentUser.sessionId().orElse(null);
        return refreshTokenService.sessions(id, Instant.now()).stream()
                .map(s -> new MySession(s, s.sessionId().equals(current)))
                .toList();
    }

    public record MySession(@JsonUnwrapped SessionView session, boolean current) {
    }

    /** Đăng xuất một phiên của chính mình — thiết bị kia mất phiên ở lần làm mới token kế tiếp (tối đa 15 phút). */
    @Transactional
    public boolean endMySession(String sessionId) {
        return refreshTokenService.revokeSession(currentUser().getId(), sessionId, Instant.now());
    }

    /** Đăng xuất mọi phiên khác của chính mình, giữ phiên đang dùng. */
    @Transactional
    public int endOtherSessions() {
        return refreshTokenService.revokeOtherSessions(currentUser().getId(),
                CurrentUser.sessionId().orElse(""), Instant.now());
    }

    private Instant startOfCurrentSession(Long userId) {
        String current = CurrentUser.sessionId().orElse(null);
        if (current == null) {
            return null;
        }
        return refreshTokenService.sessions(userId, Instant.now()).stream()
                .filter(s -> s.sessionId().equals(current))
                .map(SessionView::startedAt)
                .findFirst().orElse(null);
    }

    private TokenResponse issue(User user, Instant now, Session session, Client client) {
        return TokenResponse.of(
                jwtService.issueAccessToken(user, now, session.id()),
                refreshTokenService.issue(user, now, session, client),
                jwtService.accessTokenTtlSeconds(user),
                CurrentUserResponse.from(user, adminPortal));
    }

    /** Khu nghiệp vụ (/login) nhận mọi loại tài khoản; khu Admin (/admin/login) chỉ nhận quản trị hệ thống. */
    private static boolean inArea(User user, LoginRequest request) {
        return !request.adminArea() || user.getUserType() == UserType.SYSTEM;
    }

    /**
     * The account behind the current request.
     *
     * <p>The id comes from a token this application signed, so an id with no
     * row behind it means the account was deleted mid-session; that is a
     * credentials failure, not a 404 about a resource the caller asked for.
     */
    private User currentUser() {
        Long id = CurrentUser.id()
                .orElseThrow(() -> new BadCredentialsException("Chưa đăng nhập"));
        try {
            return userService.get(id);
        } catch (ResourceNotFoundException e) {
            throw new BadCredentialsException("Tài khoản này không còn tồn tại");
        }
    }
}
