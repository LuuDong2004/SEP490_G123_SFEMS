package com.g123.sfems.module.security.auth;

import static com.g123.sfems.module.security.auth.ForwardedForSpoofTest.wrongLogin;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Sau proxy tin cậy (ở đây giả 127.0.0.1 là nginx, khai qua APP_TRUSTED_PROXIES): IP là phần nginx thêm vào cuối
 * X-Forwarded-For, mỗi máy thật một bộ đếm; phần client tự viết phía trước vẫn bị bỏ qua.
 */
// Cấu hình riêng: pool nhỏ và đóng ngữ cảnh sau lớp, để không giữ thêm kết nối CSDL suốt lượt test.
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"APP_TRUSTED_PROXIES=127.0.0.1/32", "DB_POOL_SIZE=4"})
class TrustedProxyForwardedForTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void forwardedForFromTrustedProxyIsTheClientIp() throws Exception {
        for (int i = 0; i < 30; i++) {
            // nginx nối IP thật (203.0.113.50) sau phần client tự khai.
            assertThat(wrongLogin(http, port, "10.0.0." + i + ", 203.0.113.50")).isEqualTo(401);
        }
        assertThat(wrongLogin(http, port, "203.0.113.50")).isEqualTo(429);
        assertThat(wrongLogin(http, port, "1.2.3.4, 203.0.113.50")).isEqualTo(429);
        // Máy thật khác sau cùng proxy: bộ đếm riêng.
        assertThat(wrongLogin(http, port, "203.0.113.51")).isEqualTo(401);
    }
}
