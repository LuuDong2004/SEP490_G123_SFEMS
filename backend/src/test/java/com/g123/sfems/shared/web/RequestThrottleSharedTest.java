package com.g123.sfems.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.support.FakeRedis;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Nhịp chung đếm qua Redis: nhiều node sau nginx vẫn chung một giới hạn; Redis lỗi thì quay về xô trong máy. */
class RequestThrottleSharedTest {

    private static boolean pass(RequestThrottle node, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/rooms");
        request.setRemoteAddr(ip);
        return node.preHandle(request, new MockHttpServletResponse(), null);
    }

    /** Đợi tới đầu một cửa sổ mới để cả loạt request rơi vào cùng một cửa sổ. */
    private static void startOfWindow(long windowMs) throws InterruptedException {
        long now = System.currentTimeMillis();
        Thread.sleep(windowMs - now % windowMs + 20);
    }

    @Test
    void nodesShareTheBurst() throws Exception {
        FakeRedis redis = new FakeRedis();
        // burst 6, 1 request/giây: cửa sổ 6 giây, tối đa 6 request.
        RequestThrottle a = new RequestThrottle(true, 6, 1, 3, 1, redis.node());
        RequestThrottle b = new RequestThrottle(true, 6, 1, 3, 1, redis.node());
        RequestThrottle c = new RequestThrottle(true, 6, 1, 3, 1, redis.node());
        startOfWindow(6000);
        RequestThrottle[] nodes = {a, b, c};
        for (int i = 0; i < 6; i++) {
            assertThat(pass(nodes[i % 3], "10.9.9.1")).isTrue();
        }
        // Mỗi node mới thấy 2 request, nhưng cả cụm đã dùng hết 6.
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/rooms");
        request.setRemoteAddr("10.9.9.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThat(c.preHandle(request, response, null)).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(response.getHeader("Retry-After"))).isBetween(1, 6);
        // Người khác không bị ảnh hưởng.
        assertThat(pass(a, "10.9.9.2")).isTrue();
    }

    @Test
    void redisDownFallsBackToLocalBucket() throws Exception {
        FakeRedis redis = new FakeRedis();
        RequestThrottle node = new RequestThrottle(true, 5, 1, 3, 1, redis.node());
        redis.down(true);
        for (int i = 0; i < 5; i++) {
            assertThat(pass(node, "10.9.9.3")).isTrue();
        }
        assertThat(pass(node, "10.9.9.3")).isFalse();
    }
}
