package com.g123.sfems.module.system.activity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.g123.sfems.shared.office.XlsxWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Nhận báo của giao diện về lần xuất chạy trên trình duyệt (in PDF, xuất CSV) và xuất Excel từ bảng đang hiện.
 *
 * <p>Ai đã đăng nhập cũng gọi được. Các API này không tự ghi nhật ký mà đặt lần xuất lên request để
 * {@link ActivityLogInterceptor} ghi một dòng, người xuất lấy từ phiên đăng nhập.
 */
@RestController
public class ExportLogController {

    /**
     * @param resource tên resource của màn đã xuất, ví dụ {@code equipment}
     * @param format   {@code PDF} hoặc {@code CSV}
     * @param rows     số dòng đã xuất, không biết thì bỏ trống
     * @param detail   phạm vi, bộ lọc hoặc tiêu đề bản in
     * @param path     đường dẫn màn hình trên trình duyệt
     */
    public record ExportRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = "[a-z0-9_]+") String resource,
            @NotBlank @Pattern(regexp = "PDF|CSV") String format,
            @Min(0) @Max(100_000_000) Integer rows,
            @Size(max = 1000) String detail,
            @Size(max = 500) String path) {
    }

    /** Một cột của bảng xuất. {@code key} là khoá trong mỗi dòng. */
    public record XlsxColumn(@NotBlank @Size(max = 60) String key, @NotBlank @Size(max = 120) String label,
            @NotBlank @Pattern(regexp = "text|number") String type) {
    }

    /**
     * Xuất bảng đang hiện trên màn hình ra Excel. Dữ liệu do giao diện gửi lên, máy chủ không đọc gì từ CSDL nên không lộ thêm
     * dữ liệu nào.
     */
    public record XlsxRequest(
            @NotBlank @Size(max = 60) @Pattern(regexp = "[a-z0-9_]+") String resource,
            @NotBlank @Size(max = 150) String filename,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 300) String subtitle,
            @NotNull @Size(min = 1, max = 40) List<@Valid XlsxColumn> columns,
            @NotNull @Size(max = 50_000) List<Map<String, Object>> rows,
            /* Các trang tính thêm sau trang đầu, cùng cột, ví dụ mỗi trường một trang. */
            @Size(max = 300) List<@Valid XlsxPart> parts,
            @Size(max = 1000) String detail,
            @Size(max = 500) String path) {
    }

    /** Một trang tính thêm. */
    public record XlsxPart(@NotBlank @Size(max = 120) String name, @Size(max = 200) String title,
            @NotNull @Size(max = 50_000) List<Map<String, Object>> rows) {
    }

    @PostMapping("/api/activity_logs/exports/xlsx")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> xlsx(@Valid @RequestBody XlsxRequest body, HttpServletRequest request) {
        List<XlsxWriter.Column> columns = body.columns().stream()
                .map(c -> new XlsxWriter.Column(c.key(), c.label(), c.type())).toList();
        XlsxWriter.Sheet main = new XlsxWriter.Sheet(body.title(), body.subtitle() == null ? "" : body.subtitle(),
                columns, body.rows());
        byte[] file;
        if (body.parts() == null || body.parts().isEmpty()) {
            file = XlsxWriter.write(main);
        } else {
            List<XlsxWriter.Tab> tabs = new java.util.ArrayList<>();
            tabs.add(new XlsxWriter.Tab("Tổng hợp", main));
            for (XlsxPart p : body.parts()) {
                tabs.add(new XlsxWriter.Tab(p.name(), new XlsxWriter.Sheet(p.title() == null ? p.name() : p.title(),
                        "", columns, p.rows())));
            }
            file = XlsxWriter.writeAll(tabs);
        }
        request.setAttribute(ActivityLogInterceptor.EXPORT, new ActivityLogInterceptor.ExportEvent(body.resource(),
                "XLSX", body.rows().size(), body.detail(), body.path()));
        String name = body.filename().endsWith(".xlsx") ? body.filename() : body.filename() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(file);
    }

    @PostMapping("/api/activity_logs/exports")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Object> report(@Valid @RequestBody ExportRequest body, HttpServletRequest request) {
        request.setAttribute(ActivityLogInterceptor.EXPORT, new ActivityLogInterceptor.ExportEvent(body.resource(),
                body.format(), body.rows(), body.detail(), body.path()));
        return Map.of("success", true);
    }
}
