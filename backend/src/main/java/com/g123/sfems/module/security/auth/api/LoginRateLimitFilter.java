package com.g123.sfems.module.security.auth.api;

import com.g123.sfems.shared.cache.SharedCache;
import com.g123.sfems.shared.security.MfaRequiredException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Giới hạn số lần thử sai theo IP ở các API không cần đăng nhập: đăng nhập, làm mới token, quên và đặt lại mật khẩu.
 *
 * <p>{@code LoginGuard} đã khoá theo tài khoản, nhưng tên đăng nhập đoán được ({@code <mã trường>.<tên>}) nên một máy vẫn
 * có thể khoá hàng loạt tài khoản hoặc dò 4 lần trên mỗi tài khoản. Đếm theo IP chặn cả hai.
 * Chỉ đếm lần bị từ chối (4xx), để cả trường dùng chung một IP không chạm ngưỡng. Bước yêu cầu mã email cũng là 401 nhưng
 * không đếm. Quên mật khẩu luôn trả 200 nên đếm mọi lần.
 *
 * <p>Bộ đếm nằm ở Redis để các node dùng chung. Redis lỗi thì đếm trong bộ nhớ của node, không chặn người dùng.
 * IP lấy từ {@code getRemoteAddr()}, client không tự khai được (xem {@code server.tomcat.remoteip.internal-proxies}).
 */
@Component
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimitFilter.class);

    static final int MAX_FAILURES = 30;
    static final Duration WINDOW = Duration.ofMinutes(10);

    private static final Set<String> PATHS = Set.of(
            "/api/auth/login", "/api/auth/refresh", "/api/auth/forgot-password", "/api/auth/reset-password");
    private static final String FORGOT = "/api/auth/forgot-password";

    private record Window(Instant start, AtomicInteger failures) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final SharedCache shared;

    public LoginRateLimitFilter(SharedCache shared) {
        this.shared = shared;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = request.getRemoteAddr();
        Instant now = Instant.now();
        if (failures(ip, now) >= MAX_FAILURES) {
            reject(response);
            return;
        }
        chain.doFilter(request, response);
        int status = response.getStatus();
        boolean prompted = request.getAttribute(MfaRequiredException.PROMPTED) != null;
        if (FORGOT.equals(request.getRequestURI()) || (status >= 400 && status < 500 && !prompted)) {
            if (recordFailure(ip, now) == MAX_FAILURES) {
                log.warn("IP {} bị tạm chặn ở {} sau {} lần thử bị từ chối trong {} phút", ip,
                        request.getRequestURI(), MAX_FAILURES, WINDOW.toMinutes());
            }
        }
    }

    /** Số lần bị từ chối của IP trong cửa sổ hiện tại. Lấy từ Redis, Redis lỗi thì lấy trong bộ nhớ của node. */
    private int failures(String ip, Instant now) {
        if (shared.available()) {
            String raw = shared.getRaw(sharedKey(ip, now));
            // Sau lời gọi vẫn "available" nghĩa là Redis đã trả lời, null là chưa đếm lần nào.
            if (shared.available()) {
                return raw == null ? 0 : Integer.parseInt(raw);
            }
        }
        return local(ip, now).failures().get();
    }

    private int recordFailure(String ip, Instant now) {
        Long count = shared.increment(sharedKey(ip, now), WINDOW);
        return count != null ? count.intValue() : local(ip, now).failures().incrementAndGet();
    }

    private static String sharedKey(String ip, Instant now) {
        return "ratelimit:login:" + ip + ":" + now.toEpochMilli() / WINDOW.toMillis();
    }

    private Window local(String ip, Instant now) {
        return windows.compute(ip, (k, w) ->
                w == null || w.start().plus(WINDOW).isBefore(now) ? new Window(now, new AtomicInteger()) : w);
    }

    private static void reject(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"status\":429,\"error\":\"Too Many Requests\","
                + "\"message\":\"Thử quá nhiều lần từ máy này — thử lại sau ít phút\"}");
    }

    /** Dọn cửa sổ đã hết hạn để bảng không lớn mãi. */
    @Scheduled(fixedDelay = 600_000)
    void purge() {
        Instant cutoff = Instant.now().minus(WINDOW);
        windows.values().removeIf(w -> w.start().isBefore(cutoff));
    }
}
