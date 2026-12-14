package com.g123.sfems.module.security.token.service;

import com.g123.sfems.domain.security.token.RefreshToken;
import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.token.repo.RefreshTokenRepository;
import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import com.g123.sfems.shared.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cấp, đổi và thu hồi refresh token. Tách khỏi {@code auth} vì cả {@code AuthService} và {@code UserService} đều cần,
 * để hai lớp đó không phụ thuộc nhau. Token là chuỗi ngẫu nhiên 32 byte, không phải JWT.
 */
@Service
@Transactional(readOnly = true)
public class RefreshTokenService {

    /** 256 bit ngẫu nhiên, không đoán được. */
    private static final int TOKEN_BYTES = 32;

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /**
     * Token đã dùng mà gửi lại trong khoảng này thì coi là hai tab cùng làm mới bằng một token (dùng chung localStorage), chỉ
     * từ chối. Muộn hơn là dấu hiệu token bị đánh cắp, thu hồi cả phiên.
     */
    static final Duration REUSE_GRACE = Duration.ofSeconds(60);

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;
    private final SharedCache shared;
    private final AdminPortalPolicy adminPortal;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties, SharedCache shared,
            AdminPortalPolicy adminPortal) {
        this.repository = repository;
        this.properties = properties;
        this.shared = shared;
        this.adminPortal = adminPortal;
    }

    /** Cấp token mới và trả chuỗi gốc. CSDL chỉ lưu SHA-256 nên lộ bảng này cũng không dùng lại được token. */
    @Transactional
    public String issue(User user, Instant now, Session session, Client client) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        // Tài khoản SYSTEM: phiên không quá app.portal.admin-session-ttl tính từ lúc đăng nhập.
        Instant expiresAt = adminPortal.refreshExpiry(user.getUserType(), now, session.startedAt(),
                properties.refreshTokenTtl());
        repository.save(new RefreshToken(user, hash(raw), expiresAt, session.id(),
                session.startedAt(), truncate(client.ip(), 64), truncate(client.userAgent(), 300)));
        opened(session.id(), expiresAt, now);
        return raw;
    }

    // Sổ phiên dùng chung trên Redis.

    /**
     * Phiên còn mở không. Hỏi ở mỗi yêu cầu mang access token có {@code sid}, để đăng xuất, khoá tài khoản hay đổi mật khẩu cắt
     * phiên ngay, không đợi access token hết hạn.
     *
     * <p>Đọc ở Redis ({@code session:<sid>}: 1 là mở, 0 là đã đóng). Redis không có thì hỏi bảng refresh token rồi ghi lại.
     * Không chạy Redis thì hỏi CSDL và nhớ "mở" 30 giây trong bộ nhớ.
     *
     * <p>{@code NOT_SUPPORTED} để không mượn kết nối CSDL khi Redis đã trả lời, vì hàm này chạy ở mọi yêu cầu.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean isSessionOpen(String sessionId, Instant now) {
        if (sessionId == null) {
            return true;
        }
        if (!shared.available()) {
            // Không có Redis vẫn phải chặn token của phiên đã đăng xuất.
            Instant until = localOpen.get(sessionId);
            if (until != null && until.isAfter(now)) {
                return true;
            }
            boolean open = repository.existsBySessionIdAndRevokedAtIsNullAndExpiresAtAfter(sessionId, now);
            if (open) {
                localOpen.put(sessionId, now.plus(LOCAL_MARK));
            } else {
                localOpen.remove(sessionId);
            }
            return open;
        }
        String mark = shared.getRaw(SESSION + sessionId);
        if (mark != null) {
            return OPEN.equals(mark);
        }
        boolean open = repository.existsBySessionIdAndRevokedAtIsNullAndExpiresAtAfter(sessionId, now);
        if (open) {
            shared.putRawIfAbsent(SESSION + sessionId, OPEN, SESSION_MARK);
        } else {
            shared.putRaw(SESSION + sessionId, CLOSED, properties.accessTokenTtl());
        }
        return open;
    }

    /** Các phiên đang nhớ là mở khi không có Redis. Đóng phiên thì xoá ngay. */
    private final java.util.Map<String, Instant> localOpen = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Duration LOCAL_MARK = Duration.ofSeconds(30);

    private static final String SESSION = "session:";
    private static final String OPEN = "1";
    private static final String CLOSED = "0";
    /** Hạn của dấu "mở" trên Redis. Ngắn hơn phiên để dấu sai không tồn tại lâu. */
    private static final Duration SESSION_MARK = Duration.ofHours(1);

    /** Bỏ các dấu quá hạn, vì phiên không được hỏi lại thì dấu của nó nằm mãi trong bộ nhớ. */
    void forgetLocalMarks(Instant now) {
        localOpen.values().removeIf(until -> !until.isAfter(now));
    }

    /** Mỗi node tự dọn bộ nhớ của mình nên không cần khoá chung. */
    @Scheduled(fixedDelay = 600_000)
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void forgetLocalMarks() {
        forgetLocalMarks(Instant.now());
    }

    private void opened(String sessionId, Instant expiresAt, Instant now) {
        Duration left = Duration.between(now, expiresAt);
        Duration ttl = left.compareTo(SESSION_MARK) < 0 ? left : SESSION_MARK;
        // Không ghi đè: phiên vừa đóng ("0") mà một lần làm mới tới muộn ghi "1" thì phiên mở lại.
        shared.afterCommit(() -> shared.putRawIfAbsent(SESSION + sessionId, OPEN, ttl));
    }

    /** Dấu "đã đóng" chỉ cần sống bằng hạn của access token. */
    private void closed(String sessionId) {
        localOpen.remove(sessionId);
        shared.afterCommit(() -> shared.putRaw(SESSION + sessionId, CLOSED, properties.accessTokenTtl()));
    }

    /** Mã phiên và lúc mở. Đăng nhập mở phiên mới, làm mới token đi tiếp phiên cũ. */
    public record Session(String id, Instant startedAt) {

        public static Session open(Instant now) {
            return new Session(UUID.randomUUID().toString(), now);
        }
    }

    /** IP và trình duyệt của máy đang gọi, ghi lên token để người dùng nhận ra phiên của mình. */
    public record Client(String ip, String userAgent) {

        public static final Client UNKNOWN = new Client(null, null);
    }

    /** Một phiên đang mở cho màn "Phiên đăng nhập". {@code lastActiveAt} là lần làm mới token gần nhất. */
    public record SessionView(String sessionId, Instant startedAt, Instant lastActiveAt, Instant expiresAt, String ip,
            String userAgent) {
    }

    /** Các phiên đang mở của một tài khoản, mới dùng nhất trước. */
    @Transactional(readOnly = true)
    public List<SessionView> sessions(Long userId, Instant now) {
        return repository.findOpen(userId, now).stream()
                .map(t -> new SessionView(t.getSessionId(), t.getSessionStartedAt(), t.getCreatedAt(), t.getExpiresAt(),
                        t.getIp(), t.getUserAgent()))
                .toList();
    }

    /** Đăng xuất một phiên của tài khoản. Trả {@code false} nếu không có phiên đó. */
    @Transactional
    public boolean revokeSession(Long userId, String sessionId, Instant now) {
        List<RefreshToken> open = repository.findOpen(userId, now).stream()
                .filter(t -> t.getSessionId().equals(sessionId)).toList();
        open.forEach(t -> t.revoke(now));
        repository.saveAll(open);
        if (!open.isEmpty()) {
            closed(sessionId);
        }
        return !open.isEmpty();
    }

    /** Đăng xuất mọi phiên khác, giữ phiên đang dùng. Trả số phiên đã đăng xuất. */
    @Transactional
    public int revokeOtherSessions(Long userId, String keepSessionId, Instant now) {
        List<RefreshToken> open = repository.findOpen(userId, now).stream()
                .filter(t -> !t.getSessionId().equals(keepSessionId)).toList();
        open.forEach(t -> t.revoke(now));
        repository.saveAll(open);
        open.stream().map(RefreshToken::getSessionId).distinct().forEach(this::closed);
        return (int) open.stream().map(RefreshToken::getSessionId).distinct().count();
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * Kiểm token và đánh dấu đã dùng, mỗi token chỉ dùng một lần. Không có, đã dùng, đã thu hồi hay hết hạn đều báo cùng một lỗi.
     *
     * <p>Khi thấy token bị dùng lại thì phiên bị thu hồi ngay trong giao dịch này, nên người gọi phải để giao dịch commit khi từ
     * chối ({@code noRollbackFor}, như {@code AuthService.refresh}).
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public RefreshToken consume(String rawToken, Instant now) {
        RefreshToken token = repository.lockByTokenHash(hash(rawToken))
                .orElseThrow(RefreshTokenService::expired);
        if (!token.isUsable(now)) {
            if (token.getRevokedAt() != null && token.getRevokedAt().isBefore(now.minus(REUSE_GRACE))) {
                revokeReusedSession(token, now);
            }
            throw expired();
        }

        token.revoke(now);
        repository.save(token);
        return token;
    }

    private static BadCredentialsException expired() {
        return new BadCredentialsException("Phiên đăng nhập đã hết hạn — hãy đăng nhập lại");
    }

    /**
     * Token đã thu hồi bị gửi lại: không biết bên nào là người thật, nên đóng cả phiên. Người thật đăng nhập lại được, kẻ lấy
     * cắp thì không.
     */
    private void revokeReusedSession(RefreshToken reused, Instant now) {
        String sessionId = reused.getSessionId();
        List<RefreshToken> open = repository.findBySessionIdAndRevokedAtIsNull(sessionId);
        open.forEach(t -> t.revoke(now));
        repository.saveAll(open);
        closed(sessionId);
        log.warn("Refresh token đã thu hồi bị dùng lại — đóng phiên {} của tài khoản {}", sessionId,
                reused.getUser().getId());
    }

    /** Thu hồi một refresh token khi đăng xuất. Trả id tài khoản, null nếu không có token đó. Không bao giờ báo lỗi. */
    @Transactional
    public Long revoke(String rawToken, Instant now) {
        Optional<RefreshToken> token = repository.findByTokenHash(hash(rawToken));
        token.ifPresent(found -> {
            found.revoke(now);
            repository.save(found);
            closed(found.getSessionId());
        });
        return token.map(t -> t.getUser().getId()).orElse(null);
    }

    /** Đóng mọi phiên của một tài khoản, khi tài khoản bị khoá hoặc đổi mật khẩu. Access token đang dùng cũng bị từ chối. */
    @Transactional
    public void revokeAllFor(User user, Instant now) {
        List<RefreshToken> open = repository.findByUserAndRevokedAtIsNull(user);
        open.forEach(token -> token.revoke(now));
        repository.saveAll(open);
        open.stream().map(RefreshToken::getSessionId).distinct().forEach(this::closed);
    }

    /** Xoá token đã hết hạn. Token đã dùng hay đã thu hồi được giữ tới hết hạn để nhận ra việc dùng lại. */
    @Transactional
    public int purgeExpired(Instant now) {
        return repository.deleteExpired(now);
    }

    private static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
