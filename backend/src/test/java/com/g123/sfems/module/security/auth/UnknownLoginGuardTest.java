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

/** Bộ đếm sai của tên không tồn tại: cùng nhịp MSG02 → MSG47 → MSG80 như tài khoản thật, ở Redis hoặc trong máy. */
class UnknownLoginGuardTest {

    private static final String MSG02 = "Sai tên đăng nhập hoặc mật khẩu";

    private static void fiveWrong(UnknownLoginGuard guard, String name, Instant now) {
        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> guard.recordFailure(name, MSG02, now))
                    .isInstanceOf(BadCredentialsException.class).hasMessage(MSG02);
        }
        assertThatThrownBy(() -> guard.recordFailure(name, MSG02, now)).hasMessage(LoginGuard.lockMessage());
    }

    private static void behavesLikeARealAccount(SharedCache cache) {
        UnknownLoginGuard guard = new UnknownLoginGuard(cache);
        Instant now = Instant.now();
        assertThatCode(() -> guard.requireNotLocked("ai.do", now)).doesNotThrowAnyException();
        fiveWrong(guard, "ai.do", now);
        assertThatThrownBy(() -> guard.requireNotLocked("AI.DO ", now))
                .hasMessage(LoginGuard.lockedMessage(now.plus(LoginGuard.LOCK), now));
        // Hết 15 phút thì thử lại được, và đếm lại từ đầu.
        Instant later = now.plus(LoginGuard.LOCK).plusSeconds(1);
        assertThatCode(() -> guard.requireNotLocked("ai.do", later)).doesNotThrowAnyException();
        assertThatThrownBy(() -> guard.recordFailure("ai.do", MSG02, later)).hasMessage(MSG02);
        // Tên khác không bị kéo theo.
        assertThatCode(() -> guard.requireNotLocked("nguoi.khac", now)).doesNotThrowAnyException();
    }

    @Test
    void inMemoryWithoutRedis() {
        behavesLikeARealAccount(FakeRedis.none());
    }

    @Test
    void sharedThroughRedis() {
        FakeRedis redis = new FakeRedis();
        UnknownLoginGuard a = new UnknownLoginGuard(redis.node());
        UnknownLoginGuard b = new UnknownLoginGuard(redis.node());
        Instant now = Instant.now();
        // Năm lần sai chia cho hai node vẫn là năm lần — như bộ đếm ở CSDL của tài khoản thật.
        for (int i = 0; i < 4; i++) {
            UnknownLoginGuard node = i % 2 == 0 ? a : b;
            assertThatThrownBy(() -> node.recordFailure("x.y", MSG02, now)).hasMessage(MSG02);
        }
        assertThatThrownBy(() -> a.recordFailure("x.y", MSG02, now)).hasMessage(LoginGuard.lockMessage());
        assertThatThrownBy(() -> b.requireNotLocked("x.y", now)).hasMessageStartingWith("Tài khoản tạm khoá");
    }

    @Test
    void redisDownFallsBackToMemory() {
        FakeRedis redis = new FakeRedis();
        SharedCache cache = redis.node();
        redis.down(true);
        UnknownLoginGuard guard = new UnknownLoginGuard(cache);
        Instant now = Instant.now();
        assertThatCode(() -> guard.requireNotLocked("z", now)).doesNotThrowAnyException();
        fiveWrong(guard, "z", now);
        assertThatThrownBy(() -> guard.requireNotLocked("z", now)).hasMessageStartingWith("Tài khoản tạm khoá");
    }
}
