package com.g123.sfems.module.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.module.report.ReportService.Column;
import com.g123.sfems.module.report.ReportService.Report;
import com.g123.sfems.shared.office.SpreadsheetReader;
import com.g123.sfems.shared.office.XlsxWriter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Dòng Tổng của bản xuất Excel báo cáo khớp dòng Tổng trên màn hình. */
class ReportTotalRowTest {

    private static final List<Column> COLUMNS = List.of(new Column("name", "Môn học", "text"),
            new Column("schools", "Số trường", "number"), new Column("total", "Tổng số", "number"),
            new Column("rate", "Tỷ lệ (%)", "number"), new Column("percent", "Tỷ lệ đáp ứng (%)", "number"));

    @Test
    void totalRowAddsCountsAndTakesServerTotals() {
        Report report = new Report("x", "Báo cáo", "Toàn ngành", COLUMNS, List.of(
                Map.of("name", "Toán", "schools", 3, "total", 10L, "rate", 50, "percent", 40),
                Map.of("name", "Vật lí", "schools", 3, "total", 5L, "rate", 20, "percent", 80)),
                Map.of("percent", 53));

        Map<String, Object> total = report.totalRow();
        assertThat(total).containsEntry("name", "Tổng").containsEntry("percent", 53)
                .doesNotContainKeys("schools", "rate");
        assertThat(total.get("total")).hasToString("15");

        byte[] file = XlsxWriter.write(new XlsxWriter.Sheet(report.title(), report.subtitle(),
                COLUMNS.stream().map(c -> new XlsxWriter.Column(c.key(), c.label(), c.type())).toList(),
                report.rows(), XlsxWriter.Format.NONE, total));
        List<String> last = SpreadsheetReader.read("bao-cao.xlsx", file).getLast();
        assertThat(last).startsWith("Tổng").contains("15", "53");
    }

    @Test
    void singleRowHasNoTotal() {
        assertThat(new Report("x", "Báo cáo", "", COLUMNS,
                List.of(Map.of("name", "Toán", "total", 10))).totalRow()).isNull();
    }
}
