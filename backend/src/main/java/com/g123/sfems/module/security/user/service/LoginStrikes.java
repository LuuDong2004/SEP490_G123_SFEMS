package com.g123.sfems.module.security.user.service;

import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.shared.security.Hashes;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bộ đếm sai mật khẩu ngoài CSDL, dùng cho khoá tạm theo cặp (tài khoản, IP) và cho tên không có tài khoản. Sai đủ
 * {@code limit} lần liên tiếp thì khoá {@link LoginGuard#LOCK}, bộ đếm về 0.
 *
 * <p>Đếm ở Redis qua {@link SharedCache} để mọi node thấy chung; Redis lỗi thì đếm trong bộ nhớ của node, tối đa
 * {@link #MAX_LOCAL} khoá để gửi tên, IP ngẫu nhiên hàng loạt không làm đầy bộ nhớ. Khoá luôn là SHA-256 (xem
 * {@link #key}) nên Redis không giữ tên đăng nhập hay IP thô. Bộ đếm hết hạn sau {@link #COUNT_TTL} không sai thêm.
 */
public final class LoginStrikes {

    public static final Duration COUNT_TTL = Duration.ofDays(1);
    public static final int MAX_LOCAL = 100_000;

    private static final class Local {
        final AtomicInteger failures = new AtomicInteger();
        volatile long lockedUntil;
        volatile long touched;
    }

    private final SharedCache shared;
    private final String prefix;
    private final int limit;
    private final Map<String, Local> local = new ConcurrentHashMap<>();

    /**
     * @param prefix tiền tố khoá Redis, mỗi loại bộ đếm một tiền tố
     * @param limit  số lần sai liên tiếp thì khoá
     */
    public LoginStrikes(SharedCache shared, String prefix, int limit) {
        this.shared = shared;
        this.prefix = prefix;
        this.limit = limit;
    }

    /** Khoá băm từ các phần (vd. id tài khoản và IP). Tách bằng xuống dòng để hai cách ghép khác nhau không trùng. */
    public static String key(String... parts) {
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            joined.append(part == null ? "" : part).append('\n');
        }
        return Hashes.sha256(joined.toString());
    }

    /** Hạn khoá nếu {@code key} đang bị khoá lúc {@code now}, nếu không thì {@code null}. */
    public Instant lockedUntil(String key, Instant now) {
        Long until = readLock(key);
        return until != null && until > now.toEpochMilli() ? Instant.ofEpochMilli(until) : null;
    }

    /** Ghi một lần sai. Trả {@code true} khi lần này đủ {@code limit} và {@code key} vừa bị khoá. */
    public boolean strike(String key, Instant now) {
        Long counted = shared.increment(countKey(key), COUNT_TTL);
        Local mine = counted == null ? local(key, now) : null;
        int failures = counted != null ? counted.intValue() : mine.failures.incrementAndGet();
        if (failures < limit) {
            return false;
        }
        long until = now.plus(LoginGuard.LOCK).toEpochMilli();
        if (mine == null) {
            shared.putRaw(countKey(key), "0", COUNT_TTL);
            shared.putRaw(lockKey(key), Long.toString(until), LoginGuard.LOCK);
        } else {
            mine.failures.set(0);
            mine.lockedUntil = until;
        }
        return true;
    }

    /** Đăng nhập đúng: xoá bộ đếm. Chỉ ghi Redis khi đang có lần sai, để mỗi lần đăng nhập không tốn thêm một lệnh ghi. */
    public void clear(String key) {
        local.remove(key);
        String raw = shared.getRaw(countKey(key));
        if (raw != null && !"0".equals(raw)) {
            shared.putRaw(countKey(key), "0", COUNT_TTL);
        }
    }

    /** Bỏ các khoá trong bộ nhớ đã hết khoá và lâu không sai thêm. Bean giữ bộ đếm gọi định kỳ. */
    public void purge(long nowMillis) {
        local.values().removeIf(l -> l.lockedUntil < nowMillis && l.touched < nowMillis - COUNT_TTL.toMillis());
    }

    private Long readLock(String key) {
        if (shared.available()) {
            String raw = shared.getRaw(lockKey(key));
            // Sau lời gọi vẫn "available" nghĩa là Redis đã trả lời.
            if (shared.available()) {
                return raw == null ? null : Long.parseLong(raw);
            }
        }
        Local mine = local.get(key);
        return mine == null ? null : mine.lockedUntil;
    }

    private Local local(String key, Instant now) {
        if (local.size() >= MAX_LOCAL) {
            purge(now.toEpochMilli());
            if (local.size() >= MAX_LOCAL) {
                local.clear();
            }
        }
        Local mine = local.computeIfAbsent(key, k -> new Local());
        mine.touched = now.toEpochMilli();
        return mine;
    }

    private String countKey(String key) {
        return prefix + ":" + key;
    }

    private String lockKey(String key) {
        return prefix + "-lock:" + key;
    }
}
