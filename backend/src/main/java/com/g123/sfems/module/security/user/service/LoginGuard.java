package com.g123.sfems.module.security.user.service;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.module.security.user.repo.UserRepository;
import com.g123.sfems.shared.cache.SharedCache;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Khoá tạm sau nhiều lần sai mật khẩu, hai mức:
 * <ul>
 *   <li>Sai {@value #MAX_FAILURES_PER_IP} lần liên tiếp từ cùng một IP thì tài khoản khoá {@link #LOCK} với RIÊNG IP đó.
 *       Kẻ xấu ở máy khác đoán mật khẩu không khoá được người dùng thật đang ở máy của mình.</li>
 *   <li>Sai tổng cộng {@value #MAX_FAILURES_PER_ACCOUNT} lần liên tiếp từ mọi IP thì khoá cả tài khoản {@link #LOCK}
 *       (cột {@code failed_login_count}, {@code login_locked_until}), chặn dò mật khẩu bằng nhiều máy.</li>
 * </ul>
 * Đăng nhập đúng xoá cả hai bộ đếm.
 *
 * <p>Bộ đếm theo IP ở {@link LoginStrikes}, khoá băm từ id tài khoản, bản băm mật khẩu hiện tại và IP. Đổi hoặc đặt
 * lại mật khẩu là bản băm đổi, mọi khoá theo IP cũ tự mất hiệu lực mà không phải quét Redis.
 *
 * <p>Lần sai được ghi trong giao dịch RIÊNG ({@code REQUIRES_NEW}): lần đăng nhập ném lỗi làm giao dịch ngoài lùi
 * lại, và nếu đếm trong đó thì bộ đếm không bao giờ tăng, cùng lý do với {@code EmailMfaService.verifyForLogin}.
 */
@Service
@Transactional(readOnly = true)
public class LoginGuard {

    public static final int MAX_FAILURES_PER_IP = 5;
    public static final int MAX_FAILURES_PER_ACCOUNT = 20;
    public static final Duration LOCK = Duration.ofMinutes(15);

    private final UserRepository repository;
    private final LoginStrikes perIp;

    public LoginGuard(UserRepository repository, SharedCache shared) {
        this.repository = repository;
        this.perIp = new LoginStrikes(shared, "login-ip", MAX_FAILURES_PER_IP);
    }

    /**
     * Tài khoản đang bị khoá tạm (cả tài khoản, hoặc riêng với IP này) thì từ chối ngay, trước khi so mật khẩu, kể cả
     * mật khẩu đúng.
     */
    public void requireNotLocked(User user, String ip, Instant now) {
        if (user.getLoginLockedUntil() != null && user.getLoginLockedUntil().isAfter(now)) {
            throw new BadCredentialsException(lockedMessage(user.getLoginLockedUntil(), now));
        }
        Instant until = perIp.lockedUntil(ipKey(user, ip), now);
        if (until != null) {
            throw new BadCredentialsException(lockedMessage(until, now));
        }
    }

    /** MSG80. Dùng chung với bộ đếm tên không tồn tại ({@code UnknownLoginGuard}) để hai bên không lệch chữ. */
    public static String lockedMessage(Instant lockedUntil, Instant now) {
        long minutes = Math.max(1, (Duration.between(now, lockedUntil).toSeconds() + 59) / 60);
        return "Tài khoản tạm khoá do sai mật khẩu nhiều lần — thử lại sau " + minutes + " phút";
    }

    /** MSG47, báo ở lần sai làm tài khoản bị khoá, theo IP hay cả tài khoản đều cùng câu. */
    public static String lockMessage() {
        return "Sai mật khẩu " + MAX_FAILURES_PER_IP + " lần liên tiếp — tài khoản tạm khoá " + LOCK.toMinutes()
                + " phút";
    }

    /**
     * Ghi một lần sai mật khẩu từ {@code ip}. Lần thứ {@value #MAX_FAILURES_PER_ACCOUNT} của cả tài khoản thì khoá cả
     * tài khoản, lần thứ {@value #MAX_FAILURES_PER_IP} của IP này thì khoá riêng IP này. Luôn ném lỗi đăng nhập.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = BadCredentialsException.class)
    public void recordFailure(Long userId, String ip, String message) {
        Instant now = Instant.now();
        User user = repository.lockById(userId).orElse(null);
        if (user != null) {
            int failures = user.getFailedLoginCount() + 1;
            if (failures >= MAX_FAILURES_PER_ACCOUNT) {
                user.setFailedLoginCount(0);
                user.setLoginLockedUntil(now.plus(LOCK));
                repository.save(user);
                throw new BadCredentialsException(lockMessage());
            }
            user.setFailedLoginCount(failures);
            repository.save(user);
            if (perIp.strike(ipKey(user, ip), now)) {
                throw new BadCredentialsException(lockMessage());
            }
        }
        throw new BadCredentialsException(message);
    }

    /** Đặt lại mật khẩu xong, hoặc nhập đúng mật khẩu hiện tại khi tự đổi: xoá bộ đếm và khoá cả tài khoản. */
    @Transactional
    public void recordSuccess(User user) {
        if (user.getFailedLoginCount() != 0 || user.getLoginLockedUntil() != null) {
            user.setFailedLoginCount(0);
            user.setLoginLockedUntil(null);
            repository.save(user);
        }
    }

    /** Đăng nhập đúng từ {@code ip}: xoá bộ đếm cả tài khoản và bộ đếm của IP này. */
    @Transactional
    public void recordSuccess(User user, String ip) {
        perIp.clear(ipKey(user, ip));
        recordSuccess(user);
    }

    private static String ipKey(User user, String ip) {
        return LoginStrikes.key(String.valueOf(user.getId()), user.getPasswordHash(), ip);
    }

    @Scheduled(fixedDelay = 600_000)
    void purge() {
        perIp.purge(System.currentTimeMillis());
    }
}
