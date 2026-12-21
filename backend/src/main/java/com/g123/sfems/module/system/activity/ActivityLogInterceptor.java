package com.g123.sfems.module.system.activity;

import com.g123.sfems.shared.security.ActivityActor;
import com.g123.sfems.shared.security.ActorNames;
import com.g123.sfems.shared.security.CurrentUser;
import com.g123.sfems.shared.web.portal.Portal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Ghi nhật ký cho mọi API tại một chỗ: yêu cầu làm đổi dữ liệu và mọi lần xuất dữ liệu. Không ghi các lần chỉ xem.
 *
 * <p>Coi là xuất khi đường dẫn có {@code /export} hoặc tải tệp {@code .xlsx}. Lần in PDF, xuất CSV chạy trên trình duyệt do
 * giao diện báo lên qua {@link ExportLogController}, nơi đặt {@link ExportEvent} lên request.
 *
 * <p>Chạy ở {@code afterCompletion} để có mã trạng thái thật, kể cả thao tác bị từ chối. Ghi lỗi thì chỉ log, không làm hỏng
 * thao tác của người dùng.
 */
@Component
public class ActivityLogInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ActivityLogInterceptor.class);

    private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH", "DELETE");

    /** Làm mới token chạy định kỳ trên mọi tab nên không ghi. */
    private static final Set<String> SKIPPED = Set.of("/api/auth/refresh");

    /** {@code /api/} kèm đoạn cổng nếu có ({@code /api/school/equipment/12}), phần còn lại bắt đầu bằng tên resource. */
    private static final Pattern PORTAL_PREFIX = Pattern.compile("^/api/(?:(?:"
            + Arrays.stream(Portal.values()).map(Portal::prefix).collect(Collectors.joining("|")) + ")/)?");

    /** Thuộc tính của request chứa lần xuất do giao diện báo lên ({@link ExportEvent}). */
    static final String EXPORT = "activity.export";

    /** Một lần xuất trên trình duyệt. Người xuất lấy từ phiên đăng nhập, không nhận từ giao diện. */
    record ExportEvent(String resource, String format, Integer rows, String detail, String path) {
    }

    private final JdbcTemplate jdbc;
    private final ActorNames actors;

    public ActivityLogInterceptor(JdbcTemplate jdbc, ActorNames actors) {
        this.jdbc = jdbc;
        this.actors = actors;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        String path = request.getRequestURI();
        ExportEvent reported = request.getAttribute(EXPORT) instanceof ExportEvent e ? e : null;
        boolean file = "GET".equals(method) && path.endsWith(".xlsx");
        boolean export = reported != null || file || path.contains("/export");
        if ((!WRITES.contains(method) && !export) || SKIPPED.contains(path)) {
            return;
        }
        try {
            String[] segments = PORTAL_PREFIX.matcher(path).replaceFirst("").split("/");
            String resource = segments.length > 0 && !segments[0].isBlank() ? segments[0] : null;
            Long recordId = segments.length > 1 ? parseLong(segments[1]) : null;
            String action = action(method, segments, recordId, export);
            String format = null;
            Integer rows = null;
            String detail = null;
            String logged = path;
            if (reported != null) {
                resource = reported.resource();
                recordId = null;
                format = reported.format();
                rows = reported.rows();
                detail = reported.detail();
                logged = reported.path() == null || reported.path().isBlank() ? path : reported.path();
            } else if (export) {
                format = formatOf(response.getContentType());
                detail = request.getQueryString();
            }
            // Đăng nhập, đăng xuất chưa có phiên nên API xác thực ghi người thao tác lên request.
            Long actorId = CurrentUser.id().orElse(request.getAttribute(ActivityActor.ID_ATTRIBUTE) instanceof Long id ? id : null);
            String actorName = actorId != null ? actors.of(actorId)
                    : request.getAttribute(ActivityActor.NAME_ATTRIBUTE) instanceof String name ? name : null;
            jdbc.update("INSERT INTO activity_logs (created_at, actor_id, actor_name, method, path, resource,"
                            + " record_id, action, status_code, ip, export_format, row_count, detail)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Timestamp.from(Instant.now()), actorId, actorName, method,
                    truncate(logged, 500), truncate(resource, 60), recordId, truncate(action, 40),
                    response.getStatus(), truncate(clientIp(request), 64), truncate(format, 10), rows,
                    truncate(detail, 1000));
        } catch (RuntimeException e) {
            log.warn("Không ghi được nhật ký hoạt động cho {} {}", method, path, e);
        }
    }

    /** Tên thao tác: create, update, delete hoặc tên hành động trên đường dẫn (approve, submit…). */
    private static String action(String method, String[] segments, Long recordId, boolean export) {
        if (export) {
            return "export";
        }
        if (segments.length >= 2 && "auth".equals(segments[0])) {
            return segments[1];
        }
        if (recordId != null && segments.length > 2) {
            return segments[2];
        }
        if (recordId == null && segments.length > 1) {
            return segments[1];
        }
        return switch (method) {
            case "POST" -> "create";
            case "DELETE" -> "delete";
            default -> "update";
        };
    }

    /** Định dạng tệp đã xuất, theo {@code Content-Type} của phản hồi. */
    private static String formatOf(String contentType) {
        if (contentType == null) {
            return null;
        }
        String type = contentType.toLowerCase(Locale.ROOT);
        if (type.contains("spreadsheetml")) {
            return "XLSX";
        }
        if (type.contains("zip")) {
            return "ZIP";
        }
        if (type.contains("csv")) {
            return "CSV";
        }
        if (type.contains("pdf")) {
            return "PDF";
        }
        return null;
    }

    /** Không tự đọc X-Forwarded-For vì client khai được header này. */
    private static String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private static Long parseLong(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
