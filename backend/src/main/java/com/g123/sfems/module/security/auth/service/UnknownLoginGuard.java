package com.g123.sfems.module.security.auth.service;

import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.shared.security.Hashes;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

/**
 * Khoá tạm "giả" cho tên đăng nhập không có tài khoản (hoặc tài khoản không hoạt động, hoặc sai khu đăng nhập): sai
 * {@value LoginGuard#MAX_FAILURES} lần liên tiếp thì cũng báo MSG47 rồi MSG80 trong {@link LoginGuard#LOCK}, đúng như
 * tài khoản thật. Không có nó thì câu báo khoá chỉ hiện với tài khoản có thật — ai cũng dò được tên nào tồn tại
 * (Báo cáo 3 HT-01 3b, GBR-01).
 *
 * <p>Đếm ở Redis (chung mọi node, như bộ đếm của tài khoản thật nằm ở CSDL); không có Redis hoặc Redis lỗi thì đếm
 * trong bộ nhớ node. Khoá là SHA-256 của tên đã chuẩn hoá: người dùng hay gõ nhầm mật khẩu vào ô tên, không lưu chữ đó.
 * Bộ đếm hết hạn sau {@link #COUNT_TTL} không sai thêm — của tài khoản thật thì không hết hạn, nhưng cách nhau cả ngày
 * mới thử tiếp thì dò kiểu này chậm tới vô ích.
 */
@Component
public class UnknownLoginGuard {

    static final Duration COUNT_TTL = Duration.ofDays(1);
    /** Trần số tên nhớ trong máy: kẻ dò gửi tên ngẫu nhiên không làm đầy bộ nhớ. */
    static final int MAX_LOCAL = 100_000;

    private static final class Local {
        final AtomicInteger failures = new AtomicInteger();
        volatile long lockedUntil;
        volatile long touched;
    }

    private final SharedCache shared;
    private final Map<String, Local> local = new ConcurrentHashMap<>();

    public UnknownLoginGuard(SharedCache shared) {
        this.shared = shared;
    }

    /** Tên này đang "khoá" thì từ chối bằng MSG80, như {@link LoginGuard#requireNotLocked}. */
    public void requireNotLocked(String username, Instant now) {
        Long until = lockedUntil(key(username));
        if (until != null && until > now.toEpochMilli()) {
            throw new BadCredentialsException(LoginGuard.lockedMessage(Instant.ofEpochMilli(until), now));
        }
    }

    /** Ghi một lần sai; lần thứ {@value LoginGuard#MAX_FAILURES} thì "khoá" và báo MSG47. Luôn ném lỗi đăng nhập. */
    public void recordFailure(String username, String message, Instant now) {
        String key = key(username);
        Long counted = shared.increment(countKey(key), COUNT_TTL);
        Local mine = counted == null ? local(key, now) : null;
        int failures = counted != null ? counted.intValue() : mine.failures.incrementAndGet();
        if (failures >= LoginGuard.MAX_FAILURES) {
            long until = now.plus(LoginGuard.LOCK).toEpochMilli();
            if (mine == null) {
                shared.putRaw(countKey(key), "0", COUNT_TTL);
                shared.putRaw(lockKey(key), Long.toString(until), LoginGuard.LOCK);
            } else {
                mine.failures.set(0);
                mine.lockedUntil = until;
            }
            throw new BadCredentialsException(LoginGuard.lockMessage());
        }
        throw new BadCredentialsException(message);
    }

    private Long lockedUntil(String key) {
        if (shared.available()) {
            String raw = shared.getRaw(lockKey(key));
            // Vẫn "available" sau lời gọi = Redis đã trả lời.
            if (shared.available()) {
                return raw == null ? null : Long.parseLong(raw);
            }
        }
        Local mine = local.get(key);
        return mine == null ? null : mine.lockedUntil;
    }

    private Local local(String key, Instant now) {
        if (local.size() >= MAX_LOCAL) {
            purge();
            if (local.size() >= MAX_LOCAL) {
                local.clear();
            }
        }
        Local mine = local.computeIfAbsent(key, k -> new Local());
        mine.touched = now.toEpochMilli();
        return mine;
    }

    private static String key(String username) {
        return Hashes.sha256(username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }

    private static String countKey(String key) {
        return "login-unknown:" + key;
    }

    private static String lockKey(String key) {
        return "login-unknown-lock:" + key;
    }

    /** Bỏ tên đã hết khoá và lâu không sai thêm. */
    @Scheduled(fixedDelay = 600_000)
    void purge() {
        long now = System.currentTimeMillis();
        local.values().removeIf(l -> l.lockedUntil < now && l.touched < now - COUNT_TTL.toMillis());
    }
}
