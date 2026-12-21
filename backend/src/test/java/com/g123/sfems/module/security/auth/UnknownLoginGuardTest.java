package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.module.security.auth.service.UnknownLoginGuard;
import com.g123.sfems.module.security.user.service.LoginGuard;
import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.support.FakeRedis;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * Bộ đếm sai của tên không tồn tại chạy như của tài khoản thật: báo sai, rồi tạm khoá với IP đó, rồi báo đang khoá; đủ
 * 20 lần từ nhiều IP thì khoá với mọi IP.
 */
class UnknownLoginGuardTest {

    private static final String MSG02 = "Sai tên đăng nhập hoặc mật khẩu";
    private static final String IP = "198.51.100.7";

    private static void fiveWrong(UnknownLoginGuard guard, String name, String ip, Instant now) {
        for (int i = 1; i < LoginGuard.MAX_FAILURES_PER_IP; i++) {
            assertThatThrownBy(() -> guard.recordFailure(name, ip, MSG02, now))
                    .isInstanceOf(BadCredentialsException.class).hasMessage(MSG02);
        }
        assertThatThrownBy(() -> guard.recordFailure(name, ip, MSG02, now)).hasMessage(LoginGuard.lockMessage());
    }

    private static void behavesLikeARealAccount(SharedCache cache) {
        UnknownLoginGuard guard = new UnknownLoginGuard(cache);
        Instant now = Instant.now();
        assertThatCode(() -> guard.requireNotLocked("ai.do", IP, now)).doesNotThrowAnyException();
        fiveWrong(guard, "ai.do", IP, now);
        assertThatThrownBy(() -> guard.requireNotLocked("AI.DO ", IP, now))
                .hasMessage(LoginGuard.lockedMessage(now.plus(LoginGuard.LOCK), now));
        // Khoá theo IP: máy khác vẫn thử được.
        assertThatCode(() -> guard.requireNotLocked("ai.do", "198.51.100.8", now)).doesNotThrowAnyException();
        // Hết 15 phút thì thử lại được và đếm lại từ đầu.
        Instant later = now.plus(LoginGuard.LOCK).plusSeconds(1);
        assertThatCode(() -> guard.requireNotLocked("ai.do", IP, later)).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.recordFailure("ai.do", IP, MSG02, later)).hasMessage(MSG02);
        // Tên khác không bị khoá theo.
        assertThatCode(() -> guard.requireNotLocked("nguoi.khac", IP, now)).doesNotThrowAnyException();
    }

    @Test
    void inMemoryWithoutRedis() {
        behavesLikeARealAccount(FakeRedis.none());
    }

    @Test
    void twentyFailuresFromManyIpsLockTheNameEverywhere() {
        UnknownLoginGuard guard = new UnknownLoginGuard(FakeRedis.none());
        Instant now = Instant.now();
        int ips = LoginGuard.MAX_FAILURES_PER_ACCOUNT / LoginGuard.MAX_FAILURES_PER_IP;
        for (int i = 0; i < ips; i++) {
            fiveWrong(guard, "ten.la", "203.0.113." + i, now);
        }
        assertThatThrownBy(() -> guard.requireNotLocked("ten.la", "203.0.113.200", now))
                .hasMessage(LoginGuard.lockedMessage(now.plus(LoginGuard.LOCK), now));
    }

    @Test
    void sharedThroughRedis() {
        FakeRedis redis = new FakeRedis();
        UnknownLoginGuard a = new UnknownLoginGuard(redis.node());
        UnknownLoginGuard b = new UnknownLoginGuard(redis.node());
        Instant now = Instant.now();
        // Năm lần sai chia cho hai node vẫn tính là năm lần.
        for (int i = 0; i < 4; i++) {
            UnknownLoginGuard node = i % 2 == 0 ? a : b;
            assertThatThrownBy(() -> node.recordFailure("x.y", IP, MSG02, now)).hasMessage(MSG02);
        }
        assertThatThrownBy(() -> a.recordFailure("x.y", IP, MSG02, now)).hasMessage(LoginGuard.lockMessage());
        assertThatThrownBy(() -> b.requireNotLocked("x.y", IP, now)).hasMessageStartingWith("Tài khoản tạm khoá");
    }

    @Test
    void redisDownFallsBackToMemory() {
        FakeRedis redis = new FakeRedis();
        SharedCache cache = redis.node();
        redis.down(true);
        UnknownLoginGuard guard = new UnknownLoginGuard(cache);
        Instant now = Instant.now();
        assertThatCode(() -> guard.requireNotLocked("z", IP, now)).doesNotThrowAnyException();
        fiveWrong(guard, "z", IP, now);
        assertThatThrownBy(() -> guard.requireNotLocked("z", IP, now)).hasMessageStartingWith("Tài khoản tạm khoá");
    }
}
