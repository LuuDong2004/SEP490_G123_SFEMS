package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.module.security.auth.api.LoginRateLimitFilter;
import com.g123.sfems.support.FakeRedis;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Giới hạn 30 lần bị từ chối / 10 phút theo máy (Báo cáo 3 HT-01 3d, MSG81) đếm chung mọi node qua Redis, và Redis
 * hỏng thì quay về đếm trong máy chứ không chặn người dùng.
 */
class LoginRateLimitFilterTest {

    private static final FilterChain WRONG_PASSWORD = (req, res) -> ((MockHttpServletResponse) res).setStatus(401);

    private static int attempt(LoginRateLimitFilter node, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRequestURI("/api/auth/login");
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        node.doFilter(request, response, WRONG_PASSWORD);
        return response.getStatus();
    }

    @Test
    void threeNodesShareOneLimit() throws Exception {
        FakeRedis redis = new FakeRedis();
        LoginRateLimitFilter a = new LoginRateLimitFilter(redis.node());
        LoginRateLimitFilter b = new LoginRateLimitFilter(redis.node());
        LoginRateLimitFilter c = new LoginRateLimitFilter(redis.node());
        LoginRateLimitFilter[] nodes = {a, b, c};
        // nginx chia vòng: mỗi node chỉ thấy 10 lần, nhưng cả cụm đã 30.
        for (int i = 0; i < 30; i++) {
            assertThat(attempt(nodes[i % 3], "203.0.113.7")).isEqualTo(401);
        }
        assertThat(attempt(a, "203.0.113.7")).isEqualTo(429);
        assertThat(attempt(b, "203.0.113.7")).isEqualTo(429);
        assertThat(attempt(c, "203.0.113.7")).isEqualTo(429);
        // Máy khác không bị ảnh hưởng.
        assertThat(attempt(a, "203.0.113.8")).isEqualTo(401);
    }

    @Test
    void withoutRedisEachNodeCountsInMemory() throws Exception {
        LoginRateLimitFilter node = new LoginRateLimitFilter(FakeRedis.none());
        for (int i = 0; i < 30; i++) {
            assertThat(attempt(node, "198.51.100.1")).isEqualTo(401);
        }
        assertThat(attempt(node, "198.51.100.1")).isEqualTo(429);
        assertThat(attempt(node, "198.51.100.2")).isEqualTo(401);
    }

    @Test
    void redisFailureFallsBackToMemoryWithoutBlocking() throws Exception {
        FakeRedis redis = new FakeRedis();
        LoginRateLimitFilter node = new LoginRateLimitFilter(redis.node());
        redis.down(true);
        // Redis sập: vẫn đăng nhập được (401 vì sai mật khẩu, không phải 429 / 500).
        for (int i = 0; i < 30; i++) {
            assertThat(attempt(node, "192.0.2.5")).isEqualTo(401);
        }
        // Vẫn giữ giới hạn bằng bộ đếm trong máy.
        assertThat(attempt(node, "192.0.2.5")).isEqualTo(429);
    }

    @Test
    void successfulSignInsAreNotCounted() throws Exception {
        FakeRedis redis = new FakeRedis();
        LoginRateLimitFilter node = new LoginRateLimitFilter(redis.node());
        for (int i = 0; i < 40; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
            request.setRemoteAddr("192.0.2.9");
            MockHttpServletResponse response = new MockHttpServletResponse();
            node.doFilter(request, response, (req, res) -> ((MockHttpServletResponse) res).setStatus(200));
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }
}
