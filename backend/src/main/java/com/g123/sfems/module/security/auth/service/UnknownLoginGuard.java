package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.module.security.user.service.LoginStrikes;
import com.g123.sfems.shared.cache.SharedCache;
import java.time.Instant;
import java.util.Locale;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

/**
 * Khoá tạm cho tên đăng nhập không có tài khoản, không hoạt động, sai khu đăng nhập, hoặc tài khoản quản trị đăng nhập
 * từ IP ngoài danh sách. Chạy y hệt {@link LoginGuard} của tài khoản thật, nếu không thì ai cũng dò được tên nào tồn
 * tại: sai {@value LoginGuard#MAX_FAILURES_PER_IP} lần liên tiếp từ cùng IP thì khoá tên đó với IP đó, sai
 * {@value LoginGuard#MAX_FAILURES_PER_ACCOUNT} lần từ mọi IP thì khoá tên đó với mọi IP, cùng câu báo.
 *
 * <p>Đếm ở {@link LoginStrikes} (Redis, Redis lỗi thì bộ nhớ). Khoá là SHA-256 của tên đã chuẩn hoá (và IP), vì người
 * dùng hay gõ nhầm mật khẩu vào ô tên.
 */
@Component
public class UnknownLoginGuard {

    private final LoginStrikes byName;
    private final LoginStrikes byNameAndIp;

    public UnknownLoginGuard(SharedCache shared) {
        this.byName = new LoginStrikes(shared, "login-unknown-name", LoginGuard.MAX_FAILURES_PER_ACCOUNT);
        this.byNameAndIp = new LoginStrikes(shared, "login-unknown-ip", LoginGuard.MAX_FAILURES_PER_IP);
    }

    /** Tên đang bị khoá (với mọi IP, hoặc riêng IP này) thì từ chối, như {@link LoginGuard#requireNotLocked}. */
    public void requireNotLocked(String username, String ip, Instant now) {
        Instant until = byName.lockedUntil(nameKey(username), now);
        if (until == null) {
            until = byNameAndIp.lockedUntil(pairKey(username, ip), now);
        }
        if (until != null) {
            throw new BadCredentialsException(LoginGuard.lockedMessage(until, now));
        }
    }

    /** Ghi một lần sai, cùng thứ tự với {@link LoginGuard#recordFailure}: cả tên trước, rồi tới IP. Luôn ném lỗi. */
    public void recordFailure(String username, String ip, String message, Instant now) {
        if (byName.strike(nameKey(username), now) || byNameAndIp.strike(pairKey(username, ip), now)) {
            throw new BadCredentialsException(LoginGuard.lockMessage());
        }
        throw new BadCredentialsException(message);
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static String nameKey(String username) {
        return LoginStrikes.key(normalize(username));
    }

    private static String pairKey(String username, String ip) {
        return LoginStrikes.key(normalize(username), ip);
    }

    /** Bỏ các tên đã hết khoá và lâu không sai thêm khỏi bộ nhớ. */
    @Scheduled(fixedDelay = 600_000)
    void purge() {
        long now = System.currentTimeMillis();
        byName.purge(now);
        byNameAndIp.purge(now);
    }
}
