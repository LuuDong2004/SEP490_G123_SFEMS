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
 * Đăng nhập, làm mới token, đăng xuất và tự đổi mật khẩu.
 * Access token ngắn hạn, chỉ cho biết là ai. Refresh token dài hạn, có lưu ở CSDL nên đóng phiên được.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    /**
     * Bản băm giả để so khi tên đăng nhập không tồn tại. Nhờ vậy hai trường hợp tốn thời gian như nhau, không dò được
     * tài khoản bằng cách đo thời gian phản hồi.
     */
    private static final String DUMMY_HASH =
            "$2a$10$ff7CTQvwMv0Szb.qGXF3zeMUkV8Jjta52A6kYzGDeZY4YE2pyd.YS";

    /** Một câu báo chung cho mọi kiểu sai, để không lộ tài khoản nào tồn tại. */
    private static final String INVALID_CREDENTIALS = "Sai tên đăng nhập hoặc mật khẩu";

    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    private final AuthorizationService authorizationService;

    private final EmailMfaService emailMfa;
    private final LoginGuard loginGuard;
    private final UnknownLoginGuard unknownLogins;

    // Cho biết tài khoản bị giới hạn dòng ở resource nào, để danh sách trống nói rõ lý do.
    private final RowLevelSecurity rowLevel;

    // Giao dịch ngắn ở cuối lần đăng nhập, xem login().
    private final TransactionTemplate tx;

    // Luật cổng quản trị: IP được phép, bắt buộc xác thực qua email.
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
     * Kiểm tài khoản, mật khẩu, mã email rồi mở phiên.
     *
     * <p>Không chạy trong một giao dịch bao ngoài: so BCrypt (khoảng 100 ms) và gửi email (có khi vài giây) không được giữ
     * kết nối CSDL. Mỗi bước đọc, ghi tự mở giao dịch ngắn.
     *
     * @throws BadCredentialsException sai tên, sai mật khẩu hoặc tài khoản không hoạt động, cùng một câu báo để không lộ
     *                                 tài khoản nào tồn tại
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TokenResponse login(LoginRequest request, Client client) {
        // Khu quản trị chỉ mở cho IP được phép, kiểm trước cả mật khẩu.
        if (request.adminArea() && !adminPortal.ipAllowed(client.ip())) {
            throw AdminAccessDeniedException.ip();
        }
        // Màn /login nhận mọi loại tài khoản, kể cả quản trị. Màn /admin/login chỉ nhận quản trị, tài khoản loại khác
        // coi như không tồn tại: cùng câu báo, cùng thời gian so BCrypt, không đếm vào khoá tạm của tài khoản đó.
        Optional<User> found = userService.findForAuthentication(request.username())
                .filter(candidate -> inArea(candidate, request));
        String ip = client.ip();
        // Quản trị đăng nhập từ IP ngoài danh sách được phép (danh sách chung hoặc user_systems.allowed_ips): kiểm TRƯỚC
        // khoá tạm và mật khẩu. Lần sai từ máy này không đếm vào tài khoản thật, nên đoán mật khẩu từ máy lạ không khoá
        // được quản trị viên. Lần sai vẫn đếm ở UnknownLoginGuard như một tên không có tài khoản: người ngoài nhận đúng
        // chuỗi câu báo của một tài khoản thường, không biết tên này là quản trị hay bị giới hạn IP.
        boolean ipBlocked = found.filter(User::canSignIn)
                .filter(candidate -> candidate.getUserType() == UserType.SYSTEM)
                .filter(candidate -> !adminPortal.ipAllowed(candidate, ip))
                .isPresent();
        // Tài khoản thật đếm theo IP và cả tài khoản (LoginGuard). Tên không có, không hoạt động, sai khu, hoặc quản trị
        // ở IP bị chặn thì đếm ở UnknownLoginGuard để nhận đúng chuỗi câu báo như tài khoản thật.
        Optional<User> guarded = ipBlocked ? Optional.empty() : found.filter(User::canSignIn);
        Instant now = Instant.now();

        // Đang khoá tạm thì từ chối trước khi so mật khẩu, kể cả mật khẩu đúng.
        if (guarded.isPresent()) {
            loginGuard.requireNotLocked(guarded.get(), ip, now);
        } else {
            unknownLogins.requireNotLocked(request.username(), ip, now);
        }

        String hash = found.map(User::getPasswordHash).orElse(DUMMY_HASH);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);

        if (guarded.isPresent() && !passwordMatches) {
            // Đếm trong giao dịch riêng. Lần thứ 5 từ IP này, hoặc lần thứ 20 của cả tài khoản, thì khoá 15 phút.
            loginGuard.recordFailure(guarded.get().getId(), ip, INVALID_CREDENTIALS);
        }
        if (guarded.isEmpty() && (found.isEmpty() || !passwordMatches)) {
            unknownLogins.recordFailure(request.username(), ip, INVALID_CREDENTIALS, now);
        }
        User user = found
                .filter(candidate -> passwordMatches)
                .filter(User::canSignIn)
                .orElseThrow(() -> new BadCredentialsException(INVALID_CREDENTIALS));

        // Đúng mật khẩu nhưng IP bị chặn: báo rõ lý do. Chỉ người đã biết mật khẩu mới thấy câu này.
        if (ipBlocked) {
            throw AdminAccessDeniedException.ip();
        }

        // Hỏi mã email sau mật khẩu, để người không biết mật khẩu không biết tài khoản có bật xác thực qua email hay không.
        boolean noCode = request.code() == null || request.code().isBlank();
        if (user.isMfaEmail()) {
            // Chưa có mã thì gửi mã, verifyForLogin sẽ báo giao diện hiện ô nhập.
            if (noCode) {
                emailMfa.sendForLogin(user.getId());
            }
            emailMfa.verifyForLogin(user.getId(), request.code());
        }

        // Đọc lại tài khoản trong giao dịch cuối. Lưu bản `user` đã đọc ở trên sẽ ghi đè những gì bước kiểm mã vừa ghi,
        // làm mã email vừa dùng có hiệu lực trở lại.
        Long userId = user.getId();
        return tx.execute(status -> {
            User fresh = userService.get(userId);
            loginGuard.recordSuccess(fresh, ip);
            userService.recordLogin(fresh, now);
            return issue(fresh, now, Session.open(now), client);
        });
    }

    /**
     * Đổi refresh token lấy cặp token mới. Đọc lại tài khoản nên vai mới hoặc việc khoá tài khoản có hiệu lực ngay.
     *
     * <p>Khi từ chối (401) vẫn commit, vì token bị dùng lại thì cả phiên bị đóng trong chính giao dịch này. Đóng ở giao dịch
     * riêng sẽ cần kết nối CSDL thứ hai, nhiều yêu cầu cùng lúc là cạn pool.
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public TokenResponse refresh(String refreshToken, Client client) {
        Instant now = Instant.now();
        RefreshToken used = refreshTokenService.consume(refreshToken, now);
        User user = used.getUser();
        if (user.getUserType() == UserType.SYSTEM && !adminPortal.ipAllowed(user, client.ip())) {
            // Giao dịch lùi lại nên token chưa bị dùng, máy được phép vẫn làm mới tiếp được.
            throw AdminAccessDeniedException.ip();
        }

        if (!user.canSignIn()) {
            // Tài khoản bị khoá khi phiên đang mở. Token đã dùng ở trên nên phiên kết thúc luôn.
            throw new BadCredentialsException("Tài khoản này đã bị khoá");
        }
        // Token mới vẫn thuộc phiên đã mở lúc đăng nhập.
        return issue(user, now, new Session(used.getSessionId(), used.getSessionStartedAt()), client);
    }

    /**
     * Đóng một phiên. Không bao giờ báo lỗi, kể cả khi token hết hạn, đã thu hồi hay sai định dạng.
     * Trả id tài khoản cho nhật ký hoạt động, null nếu token không có hoặc không hợp lệ.
     */
    @Transactional
    public Long logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            return refreshTokenService.revoke(refreshToken, Instant.now());
        }
        return null;
    }

    /** Tài khoản đang đăng nhập, đọc lại từ CSDL. */
    public CurrentUserResponse me() {
        return CurrentUserResponse.from(currentUser(), adminPortal);
    }

    /** Vai và mã quyền hiện tại của mình, lấy từ {@link AuthorityCache}. */
    public AuthoritiesResponse authorities() {
        Long id = CurrentUser.id().orElseThrow(() -> new BadCredentialsException("Chưa đăng nhập"));
        return authorizationService.entryOf(id)
                .map(entry -> AuthoritiesResponse.from(entry, rowLevel.scopedResourcesFor(id)))
                .orElseThrow(() -> new BadCredentialsException("Tài khoản này không còn tồn tại"));
    }

    /** Tự đổi mật khẩu. Mọi phiên bị đóng, trả cặp token mới để người vừa đổi không bị đăng xuất. */
    @Transactional
    public TokenResponse changePassword(ChangePasswordRequest request, Client client) {
        User user = currentUser();
        // Lấy mốc mở phiên trước khi đổi, vì đổi xong mọi token đã bị thu hồi. Hạn phiên tối đa vẫn tính từ lúc đăng nhập.
        Instant startedAt = startOfCurrentSession(user.getId());
        User updated = userService.changeOwnPassword(
                user.getId(), request.currentPassword(), request.newPassword(), client.ip());
        Instant now = Instant.now();
        // Phải dùng mã phiên mới: đổi mật khẩu đóng mọi mã phiên cũ, giữ mã cũ thì access token mới bị 401 ngay.
        return issue(updated, now, new Session(Session.open(now).id(), startedAt == null ? now : startedAt), client);
    }

    /** Các phiên đang mở của chính mình, có đánh dấu phiên đang dùng. */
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

    /** Đăng xuất một phiên của chính mình. Access token của phiên đó cũng bị từ chối, xem {@code isSessionOpen}. */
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

    /** Màn /login nhận mọi loại tài khoản, màn /admin/login chỉ nhận quản trị hệ thống. */
    private static boolean inArea(User user, LoginRequest request) {
        return !request.adminArea() || user.getUserType() == UserType.SYSTEM;
    }

    /** Tài khoản của yêu cầu hiện tại. Không còn dòng trong CSDL nghĩa là vừa bị xoá, báo lỗi đăng nhập chứ không phải 404. */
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
