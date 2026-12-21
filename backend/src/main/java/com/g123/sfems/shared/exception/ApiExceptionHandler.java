package com.g123.sfems.shared.exception;

import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.MfaRequiredException;
import com.g123.sfems.shared.security.rowlevel.PolicyValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelViolationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.g123.sfems.shared.storage.ObjectStorage;
import org.slf4j.LoggerFactory;

/**
 * Đổi exception từ controller và filter bảo mật thành JSON. Luôn phải có body, vì data provider gọi
 * {@code response.json()} trên mọi phản hồi lỗi.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(ResourceNotFoundException e) {
        return body(HttpStatus.NOT_FOUND, e.getMessage(), Map.of());
    }

    /** Không kết nối được kho tệp (MinIO), là lỗi hạ tầng tạm thời. */
    @ExceptionHandler(ObjectStorage.StorageException.class)
    public ResponseEntity<Map<String, Object>> handleStorage(ObjectStorage.StorageException e) {
        LoggerFactory.getLogger(ApiExceptionHandler.class).error(e.getMessage(), e);
        return body(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage() + " — thử lại sau hoặc báo quản trị viên", Map.of());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(ConflictException e) {
        return body(HttpStatus.CONFLICT, e.getMessage(), Map.of());
    }

    /** Tài khoản bật xác thực hai lớp, cần nhập thêm mã. */
    @ExceptionHandler(MfaRequiredException.class)
    public ResponseEntity<Map<String, Object>> handleMfaRequired(MfaRequiredException e, HttpServletRequest request) {
        request.setAttribute(MfaRequiredException.PROMPTED, Boolean.TRUE);
        ResponseEntity<Map<String, Object>> response = body(HttpStatus.UNAUTHORIZED, e.getMessage(), Map.of());
        response.getBody().put("mfaRequired", true);
        return response;
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleBadCredentials(BadCredentialsException e) {
        return body(HttpStatus.UNAUTHORIZED, e.getMessage(), Map.of());
    }

    /**
     * Không có access token, hoặc token hết hạn, không hợp lệ. Lỗi này đến từ filter qua
     * {@code RestAuthenticationEntryPoint}. Frontend nhận 401 sẽ làm mới token, không được thì đăng xuất.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthenticated(AuthenticationException e) {
        return body(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã hết hạn hoặc không hợp lệ — hãy đăng nhập lại", Map.of());
    }

    /**
     * Khu quản trị từ chối: IP không được phép hoặc tài khoản quản trị chưa bật xác thực hai lớp.
     * {@code adminBlock} ({@code ip} / {@code mfa}) cho frontend biết lý do.
     */
    @ExceptionHandler(AdminAccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAdminBlocked(AdminAccessDeniedException e) {
        ResponseEntity<Map<String, Object>> response = body(HttpStatus.FORBIDDEN, e.getMessage(), Map.of());
        response.getBody().put("adminBlock", e.getReason().name().toLowerCase());
        return response;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException e) {
        return body(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này", Map.of());
    }

    /** Lỗi {@code @Valid} trên body. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidBody(MethodArgumentNotValidException e) {
        Map<String, Object> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        // Kèm lỗi đầu tiên vào câu chung, vì ô sai có thể không hiện trên form (hộp thoại con, trường tự gửi).
        return body(HttpStatus.UNPROCESSABLE_CONTENT, invalid(errors), errors);
    }

    private static String invalid(Map<String, Object> errors) {
        return errors.values().stream().findFirst()
                .map(first -> "Dữ liệu chưa hợp lệ: " + first)
                .orElse("Dữ liệu chưa hợp lệ");
    }

    /** Quy tắc nghiệp vụ gắn với một ô, cùng dạng 422 với lỗi {@code @Valid}. */
    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<Map<String, Object>> handleFieldRule(FieldValidationException e) {
        return body(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage(), e.errors());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException e) {
        // getMessage() là đường dẫn Java ("create.request.name: ..."), nên lấy câu báo của từng vi phạm.
        Map<String, Object> errors = new LinkedHashMap<>();
        e.getConstraintViolations().forEach(v -> {
            String path = v.getPropertyPath().toString();
            errors.putIfAbsent(path.substring(path.lastIndexOf('.') + 1), v.getMessage());
        });
        return body(HttpStatus.UNPROCESSABLE_CONTENT, invalid(errors), errors);
    }

    /**
     * Bản ghi sau khi ghi nằm ngoài phạm vi dữ liệu của người gọi. Trả 422 chứ không phải 403 / 404, vì người gọi vẫn thấy
     * bản ghi, chỉ giá trị mới bị từ chối.
     */
    @ExceptionHandler(RowLevelViolationException.class)
    public ResponseEntity<Map<String, Object>> handleRowLevel(RowLevelViolationException e) {
        Map<String, Object> errors = e.field() == null
                ? Map.of()
                : Map.of(e.field(), "outside your data scope");
        return body(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage(), errors);
    }

    /**
     * Chính sách phân quyền dòng không hợp lệ (sai trường, sai toán tử, sai giá trị), chỉ xảy ra khi lưu chính sách.
     */
    @ExceptionHandler(PolicyValidationException.class)
    public ResponseEntity<Map<String, Object>> handlePolicyValidation(PolicyValidationException e) {
        Map<String, Object> errors = e.node() == null
                ? Map.of()
                : Map.of("scope", e.node());
        return body(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage(), errors);
    }

    /**
     * Database từ chối một lần ghi. Phân theo SQLSTATE của PostgreSQL để báo đúng loại lỗi, kèm tên ô khi biết.
     * Đây chỉ là lớp dự phòng, service phải kiểm trước để câu báo đúng nghiệp vụ.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleIntegrityViolation(DataIntegrityViolationException e) {
        Throwable root = e.getMostSpecificCause();
        String state = root instanceof SQLException sql ? sql.getSQLState() : null;
        ServerErrorMessage server = root instanceof PSQLException pg ? pg.getServerErrorMessage() : null;
        String text = root.getMessage() == null ? "" : root.getMessage();
        String column = server == null ? null : server.getColumn();
        String constraint = server == null ? null : server.getConstraint();
        if (state == null) {
            LOG.warn("Vi phạm ràng buộc dữ liệu không rõ loại", e);
            return body(HttpStatus.CONFLICT, "Không lưu được: dữ liệu vi phạm một ràng buộc của hệ thống", Map.of());
        }
        switch (state) {
            case "22001": {
                Matcher m = TOO_LONG.matcher(text);
                return body(HttpStatus.UNPROCESSABLE_CONTENT, m.find()
                        ? "Nội dung nhập quá dài — có ô vượt quá " + m.group(1) + " ký tự"
                        : "Nội dung nhập quá dài so với giới hạn của ô", Map.of());
            }
            case "22003":
                return body(HttpStatus.UNPROCESSABLE_CONTENT, "Có số nhập quá lớn so với giới hạn của ô", Map.of());
            case "23502": {
                String field = column == null ? null : camel(column);
                return body(HttpStatus.UNPROCESSABLE_CONTENT,
                        "Thiếu thông tin bắt buộc" + (column == null ? "" : ": " + label(column)),
                        // Cột khoá ngoại (…_id) là ô chọn, còn lại là ô nhập.
                        field == null ? Map.of() : Map.of(field, (column.endsWith("_id") ? "Vui lòng chọn " : "Vui lòng nhập ")
                                + label(column).toLowerCase(java.util.Locale.ROOT)));
            }
            case "23505": {
                Matcher m = DUPLICATE.matcher(server == null || server.getDetail() == null ? text : server.getDetail());
                if (m.find()) {
                    // Cột cuối của khoá là cột người dùng nhập, các cột trước là phạm vi (trường, năm học).
                    String[] columns = m.group(1).split(",\\s*");
                    String[] values = m.group(2).split(",\\s*");
                    String last = columns[columns.length - 1].replaceAll("[^a-z0-9_]", "");
                    String value = values[values.length - 1];
                    String message = "%s \"%s\" đã tồn tại — nhập giá trị khác".formatted(capitalize(label(last)), value);
                    return body(HttpStatus.CONFLICT, message, Map.of(camel(last), "Đã tồn tại"));
                }
                return body(HttpStatus.CONFLICT, "Dữ liệu bị trùng với một bản ghi đã có", Map.of());
            }
            case "23503":
                // Cùng mã lỗi cho hai trường hợp: xoá dòng đang được dùng, hoặc trỏ tới dòng không có.
                return body(HttpStatus.CONFLICT, text.contains("is not present")
                        ? "Một mục được chọn không còn tồn tại — tải lại trang rồi chọn lại"
                        : "Không xoá được: bản ghi này đang được dùng ở nơi khác", Map.of());
            case "23514":
                LOG.warn("Vi phạm CHECK {} chưa được service kiểm trước", constraint);
                return body(HttpStatus.UNPROCESSABLE_CONTENT, "Dữ liệu chưa hợp lệ"
                        + (constraint == null ? "" : " (ràng buộc " + constraint + ")")
                        + " — kiểm tra lại các ô vừa nhập", Map.of());
            default:
                LOG.warn("Vi phạm ràng buộc dữ liệu {}", state, e);
                return body(HttpStatus.CONFLICT, "Không lưu được: dữ liệu vi phạm một ràng buộc của hệ thống", Map.of());
        }
    }

    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final Pattern TOO_LONG = Pattern.compile("character varying\\((\\d+)\\)");
    private static final Pattern DUPLICATE = Pattern.compile("Key \\(([^)]*)\\)=\\((.*)\\) already exists");

    /** Tên cột → tên hiển thị, cột không có ở đây thì trả nguyên tên. */
    private static final Map<String, String> COLUMN_LABELS = Map.ofEntries(
            Map.entry("code", "mã"), Map.entry("name", "tên"), Map.entry("username", "tên đăng nhập"),
            Map.entry("email", "email"), Map.entry("short_code", "mã hai ký tự"), Map.entry("moet_code", "mã định danh"),
            Map.entry("school_id", "trường"), Map.entry("phone", "số điện thoại"), Map.entry("serial_number", "số serial"),
            Map.entry("title", "tiêu đề"), Map.entry("user_id", "tài khoản"), Map.entry("prefix", "ký hiệu đầu"));

    private static String label(String column) {
        return COLUMN_LABELS.getOrDefault(column, column);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Đổi tên cột thành tên ô trên form: {@code short_code} → {@code shortCode}, {@code school_id} → {@code school}.
     */
    private static String camel(String column) {
        String base = column.endsWith("_id") ? column.substring(0, column.length() - 3) : column;
        StringBuilder out = new StringBuilder();
        boolean upper = false;
        for (char c : base.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                out.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return out.toString();
    }

    /** Body không đọc được: JSON hỏng, số / ngày / lựa chọn sai dạng. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException e) {
        // Biết ô nào sai thì trả kèm tên ô để form tô đỏ đúng chỗ.
        String field = jsonField(e.getMostSpecificCause());
        if (field != null) {
            return body(HttpStatus.BAD_REQUEST, "Có ô mang giá trị không hợp lệ — xem ô tô đỏ",
                    Map.of(field, fieldMessage(e.getMostSpecificCause())));
        }
        return body(HttpStatus.BAD_REQUEST,
                "Dữ liệu gửi lên không đúng định dạng — kiểm tra lại các ô số, ngày và ô chọn", Map.of());
    }

    /** Câu báo theo kiểu của ô: ô số vượt kiểu hay số lẻ vào ô số nguyên thì báo về số, câu chọn lại chỉ cho ô chọn. */
    private static String fieldMessage(Throwable cause) {
        Class<?> target = null;
        if (cause instanceof tools.jackson.databind.exc.MismatchedInputException mi) {
            target = mi.getTargetType();
        } else if (cause instanceof tools.jackson.core.exc.InputCoercionException ic) {
            target = ic.getTargetType();
        }
        if (target != null) {
            boolean integral = target == Integer.class || target == int.class || target == Long.class
                    || target == long.class || target == Short.class || target == short.class
                    || target == java.math.BigInteger.class;
            if (integral) {
                return "Nhập số nguyên trong khoảng cho phép — số quá lớn hoặc có phần lẻ";
            }
            if (Number.class.isAssignableFrom(target) || (target.isPrimitive() && target != boolean.class)) {
                return "Nhập một số hợp lệ trong khoảng cho phép";
            }
            if (java.time.temporal.Temporal.class.isAssignableFrom(target)) {
                return "Ngày giờ không hợp lệ";
            }
        }
        return "Giá trị không hợp lệ — chọn lại trong danh sách";
    }

    /** Đường dẫn ô trong JSON ({@code structure}, {@code building.id}), bỏ chỉ số mảng. Không biết thì {@code null}. */
    private static String jsonField(Throwable cause) {
        if (!(cause instanceof tools.jackson.core.JacksonException je) || je.getPath().isEmpty()) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (tools.jackson.core.JacksonException.Reference r : je.getPath()) {
            if (r.getPropertyName() != null) {
                out.append(out.isEmpty() ? "" : ".").append(r.getPropertyName());
            }
        }
        return out.isEmpty() ? null : out.toString();
    }

    /** Tham số trên đường dẫn / query sai kiểu, ví dụ {@code /api/rooms/abc}. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return body(HttpStatus.BAD_REQUEST, "Tham số \"%s\" không hợp lệ".formatted(e.getName()), Map.of());
    }

    /**
     * Các lỗi còn lại. Exception của Spring MVC (404, 405, 415…) giữ mã của nó, lỗi khác thì ghi log và trả câu chung.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception e) {
        if (e instanceof ErrorResponse known) {
            HttpStatus status = HttpStatus.resolve(known.getStatusCode().value());
            if (status != null && status.is4xxClientError()) {
                return body(status, switch (status) {
                    case NOT_FOUND -> "Không tìm thấy đường dẫn được yêu cầu";
                    case METHOD_NOT_ALLOWED -> "Thao tác này không được hỗ trợ";
                    case UNSUPPORTED_MEDIA_TYPE -> "Định dạng dữ liệu gửi lên không được hỗ trợ";
                    case CONTENT_TOO_LARGE -> "Tệp tải lên quá lớn";
                    default -> "Yêu cầu không hợp lệ";
                }, Map.of());
            }
        }
        LOG.error("Lỗi chưa được xử lý", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR,
                "Hệ thống gặp lỗi khi xử lý yêu cầu — thử lại, nếu vẫn lỗi hãy báo quản trị viên", Map.of());
    }

    /** Giá trị enum / id không hợp lệ do DTO từ chối. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException e) {
        return body(HttpStatus.BAD_REQUEST, e.getMessage(), Map.of());
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String message, Map<String, Object> errors) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("timestamp", Instant.now().toString());
        payload.put("status", status.value());
        payload.put("error", status.getReasonPhrase());
        payload.put("message", message);
        if (!errors.isEmpty()) {
            payload.put("errors", errors);
        }
        return ResponseEntity.status(status).body(payload);
    }
}
