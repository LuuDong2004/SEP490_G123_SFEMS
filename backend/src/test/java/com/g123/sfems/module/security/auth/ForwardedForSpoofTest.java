package com.g123.sfems.module.security.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * D-023 (Báo cáo 5.4 SEC-13): client nối thẳng cổng ứng dụng từ 127.0.0.1, mỗi lần tự khai một X-Forwarded-For khác.
 * Cấu hình mặc định không tin proxy nào, nên mọi lần đều tính cho 127.0.0.1 và lần thứ 31 bị chặn (MSG81).
 */
// Cấu hình riêng: pool nhỏ và đóng ngữ cảnh sau lớp, để không giữ thêm kết nối CSDL suốt lượt test.
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "DB_POOL_SIZE=4")
class ForwardedForSpoofTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    static int wrongLogin(HttpClient http, int port, String forwardedFor) throws Exception {
        String body = "{\"username\":\"khong.ton.tai." + UUID.randomUUID() + "\",\"password\":\"Sai@12345678\"}";
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void spoofedForwardedForDoesNotOpenNewCounters() throws Exception {
        for (int i = 1; i <= 30; i++) {
            assertThat(wrongLogin(http, port, "203.0.113." + i)).isEqualTo(401);
        }
        assertThat(wrongLogin(http, port, "203.0.113.99")).isEqualTo(429);
        assertThat(wrongLogin(http, port, "198.51.100.1, 203.0.113.100")).isEqualTo(429);
        assertThat(wrongLogin(http, port, null)).isEqualTo(429);
    }
}
