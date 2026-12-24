package com.g123.sfems.module.report;

import com.g123.sfems.shared.web.HeavyQuery;
import com.g123.sfems.shared.office.XlsxWriter;
import com.g123.sfems.shared.office.DownloadNames;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API báo cáo {@code /api/reports}: bảng điều khiển, danh mục báo cáo, xem và xuất Excel từng báo cáo.
 * Bộ lọc riêng của từng báo cáo khai ở {@link ReportFilters}. PDF do màn báo cáo in từ trình duyệt.
 * Đường dẫn xuất chứa {@code /export} để nhật ký hoạt động ghi lại lần xuất.
 */
@HeavyQuery
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reports;
    private final DashboardService dashboard;

    public ReportController(ReportService reports, DashboardService dashboard) {
        this.reports = reports;
        this.dashboard = dashboard;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('reports:read')")
    public DashboardService.Dashboard dashboard(
            @RequestParam(defaultValue = "month") String period,
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(required = false) Long yearId) {
        return dashboard.build(period, days, yearId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('reports:read')")
    public List<ReportService.Definition> definitions() {
        return ReportService.DEFINITIONS;
    }

    @GetMapping("/{name}")
    @PreAuthorize("hasAuthority('reports:read')")
    public ReportService.Report report(@PathVariable String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Long bodyId,
            @RequestParam(required = false) Long levelId,
            @RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String choice,
            @RequestParam(required = false) Long typeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String condition,
            @RequestParam(required = false) Long yearId,
            @RequestParam(required = false) Long campusId) {
        return reports.build(name, new ReportService.Params(from, to, year, bodyId, levelId, schoolId, group, choice,
                typeId, status, condition, campusId, yearId));
    }

    /** Biểu số liệu CSVC theo từng phòng, để xem trên màn. */
    @GetMapping("/csvc-statistics/rooms")
    @PreAuthorize("hasAuthority('reports:read')")
    public List<Map<String, Object>> csvcRooms(@RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) Long campusId) {
        return reports.csvcRooms(roomParams(schoolId, campusId));
    }

    @GetMapping("/csvc-statistics/rooms/export")
    @PreAuthorize("hasAuthority('reports:export')")
    public ResponseEntity<byte[]> csvcRoomsExport(@RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) Long campusId) {
        String file = "Bieu so lieu CSVC theo phong - " + LocalDate.now() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(reports.csvcRoomsWorkbook(roomParams(schoolId, campusId)));
    }

    private static ReportService.Params roomParams(Long schoolId, Long campusId) {
        return new ReportService.Params(null, null, null, null, null, schoolId, null, null, null, null, null,
                campusId, null);
    }

    @GetMapping("/{name}/export")
    @PreAuthorize("hasAuthority('reports:export')")
    public ResponseEntity<byte[]> export(@PathVariable String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Long bodyId,
            @RequestParam(required = false) Long levelId,
            @RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String choice,
            @RequestParam(required = false) Long typeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String condition,
            @RequestParam(required = false) Long yearId,
            @RequestParam(required = false) Long campusId) {
        ReportService.Params params = new ReportService.Params(from, to, year, bodyId, levelId, schoolId, group, choice,
                typeId, status, condition, campusId, yearId);
        ReportService.Report report = reports.build(name, params);
        // Biểu số liệu CSVC dùng đúng bố cục mẫu của Sở, không dùng bảng chung.
        byte[] body = CsvcStatisticsReport.NAME.equals(name) ? reports.csvcWorkbook(params)
                : XlsxWriter.write(new XlsxWriter.Sheet(report.title(), report.subtitle(),
                report.columns().stream().map(c -> new XlsxWriter.Column(c.key(), c.label(), c.type())).toList(),
                report.rows(), XlsxWriter.Format.NONE, report.totalRow()));
        String file = DownloadNames.safe(report.title()) + " - " + LocalDate.now() + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(body);
    }
}
