package com.g123.sfems.module.report;

import com.g123.sfems.module.school.procurement.AdequacyService;
import com.g123.sfems.module.school.procurement.YearAdequacyService;
import com.g123.sfems.module.school.yearprofile.YearStandardService;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Báo cáo mức đáp ứng danh mục thiết bị tối thiểu, gộp theo đơn vị, môn học hoặc khối lớp.
 * Năm hiện tại lấy các dòng của {@link AdequacyService}, năm đã qua lấy của {@link YearAdequacyService}, ở đây chỉ
 * cộng. Mọi cột đếm loại thiết bị, không cộng số lượng vì đơn vị tính khác nhau. Tỷ lệ = số loại đủ ÷ số loại theo định
 * mức.
 */
final class AdequacyReports {

    static final String NAME = "adequacy";
    static final String TITLE = "Mức đáp ứng danh mục thiết bị tối thiểu";
    static final String SHARED_GRADES = "Dùng chung các khối";
    static final String NO_SUBJECT = "Chưa gắn môn";

    private static final List<String> LEVEL_ORDER = List.of("TH", "THCS", "THPT");

    private final JdbcTemplate jdbc;
    private final ReportService reports;
    private final AdequacyService adequacy;
    private final YearAdequacyService yearAdequacy;
    private final YearStandardService yearStandards;

    AdequacyReports(JdbcTemplate jdbc, ReportService reports, AdequacyService adequacy,
            YearAdequacyService yearAdequacy, YearStandardService yearStandards) {
        this.jdbc = jdbc;
        this.reports = reports;
        this.adequacy = adequacy;
        this.yearAdequacy = yearAdequacy;
        this.yearStandards = yearStandards;
    }

    /** Một thiết bị của danh mục tối thiểu ở một trường. */
    record Line(String subject, String gradeLevels, Integer required, int current, Integer shortage, Integer surplus,
            boolean met, boolean unknown) {
    }

    record SchoolLines(Long id, String code, String name, String level, String levelCode, boolean hasEquipment,
            List<Line> lines) {
    }

    /** Một nhóm đang cộng. */
    private static final class Sum {
        final Map<String, Object> head = new LinkedHashMap<>();
        Comparable<?>[] order;
        boolean hasEquipment;
        int current;
        int shortage;
        int surplus;
        int items;
        int met;
        int unknown;

        void add(Line l) {
            items++;
            if (l.met()) {
                met++;
            }
            if (l.unknown()) {
                unknown++;
            }
            if (l.current() > 0) {
                current++;
            }
            if (l.shortage() != null && l.shortage() > 0) {
                shortage++;
            }
            if (l.surplus() != null && l.surplus() > 0) {
                surplus++;
            }
        }

        Map<String, Object> row() {
            Map<String, Object> row = new LinkedHashMap<>(head);
            row.put("required", items);
            row.put("current", current);
            row.put("shortage", shortage);
            row.put("surplus", surplus);
            row.put("met", met);
            row.put("unknown", unknown);
            row.put("percent", percent(met, items));
            return row;
        }
    }

    ReportService.Report build(ReportService.Params p, String group) {
        List<SchoolLines> schools = p.yearId() != null ? ofYear(p) : current(p);
        Map<String, Sum> sums = new LinkedHashMap<>();
        Sum total = new Sum();
        for (SchoolLines s : schools) {
            if ("school".equals(group)) {
                // Trường chưa có dòng nào (cấp học chưa có danh mục) vẫn hiện trên bảng.
                Sum sum = sums.computeIfAbsent("s" + s.id(), k -> schoolHead(s));
                s.lines().forEach(sum::add);
            } else {
                for (Line l : s.lines()) {
                    String key = "subject".equals(group) ? subjectOf(l) : gradeKey(s, l);
                    sums.computeIfAbsent(key, k -> "subject".equals(group) ? subjectHead(l) : gradeHead(s, l)).add(l);
                }
            }
            s.lines().forEach(total::add);
        }
        List<Sum> ordered = new ArrayList<>(sums.values());
        ordered.sort(comparator(group));
        List<Map<String, Object>> rows = ordered.stream().map(Sum::row).collect(Collectors.toCollection(ArrayList::new));
        // Tỷ lệ của dòng Tổng tính lại trên tổng số loại, không cộng tỷ lệ các dòng.
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("percent", percent(total.met, total.items));
        return new ReportService.Report(NAME, TITLE + " " + ReportService.groupTitle(group), reports.subtitle(p, null),
                columns(group), rows, totals);
    }

    // ------------------------------------------------------------------ nguồn số liệu

    /** Năm hiện tại: các dòng định mức của từng trường trong phạm vi và bộ lọc. */
    private List<SchoolLines> current(ReportService.Params p) {
        Set<Long> ids = new HashSet<>(jdbc.queryForList("SELECT s.id FROM schools s WHERE TRUE" + reports.scope("s.id", p),
                Long.class));
        List<SchoolLines> out = new ArrayList<>();
        adequacy.eachSchool(ids, p.campusId(), a -> {
            List<Line> lines = new ArrayList<>();
            for (AdequacyService.NormRow r : a.rows()) {
                // Dòng tự chọn và dòng phụ lục không ghi số thì không tính đủ / thiếu.
                if (r.minQuantity() == null || r.optional()) {
                    continue;
                }
                boolean known = r.required() != null;
                lines.add(new Line(r.subjectName(), r.gradeLevels(), r.required(), r.current(), r.shortage(),
                        r.surplus(), known && r.shortage() == 0, !known));
            }
            out.add(new SchoolLines(a.schoolId(), a.schoolCode(), a.schoolName(), a.level(), a.levelCode(),
                    a.hasEquipment(), lines));
        });
        return out;
    }

    /** Năm học đã qua: tính theo dữ liệu và đợt kiểm kê của năm đó, dùng số theo điều chỉnh của trường. */
    private List<SchoolLines> ofYear(ReportService.Params p) {
        Set<Long> schools = new HashSet<>(jdbc.queryForList("SELECT DISTINCT e.school_id FROM equipment e WHERE TRUE"
                + reports.scope("e.school_id", p), Long.class));
        // Dòng chuẩn theo năm không mang lớp áp dụng nên đọc từ dòng định mức.
        Map<Long, String> grades = new HashMap<>();
        jdbc.query("SELECT id, grade_levels FROM equipment_norms WHERE grade_levels IS NOT NULL",
                rs -> {
                    grades.put(rs.getLong(1), rs.getString(2));
                });
        List<SchoolLines> out = new ArrayList<>();
        yearStandards.results(schools, yearAdequacy.year(p.yearId())).values().forEach(r -> {
            List<Line> lines = new ArrayList<>();
            for (YearAdequacyService.Row x : r.rowsOf(p.campusId())) {
                Integer required = x.requiredAdjusted();
                lines.add(new Line(x.subjectName(), x.normId() == null ? null : grades.get(x.normId()), required,
                        x.current(), required == null ? null : x.shortageAdjusted(),
                        required == null ? null : x.surplus(),
                        x.shortageAdjusted() != null && x.shortageAdjusted() == 0,
                        x.requiredTt() == null && x.outsideNeed() == null));
            }
            out.add(new SchoolLines(r.schoolId(), r.schoolCode(), r.schoolName(), r.levelName(), r.levelCode(),
                    r.hasEquipment(), lines));
        });
        return out;
    }

    // ------------------------------------------------------------------ chiều tổng hợp

    private static Sum schoolHead(SchoolLines s) {
        Sum sum = new Sum();
        sum.head.put("code", s.code());
        sum.head.put("name", s.name());
        sum.head.put("level", s.level());
        sum.hasEquipment = s.hasEquipment();
        return sum;
    }

    private static String subjectOf(Line l) {
        return l.subject() == null || l.subject().isBlank() ? NO_SUBJECT : l.subject();
    }

    private static Sum subjectHead(Line l) {
        Sum sum = new Sum();
        sum.head.put("name", subjectOf(l));
        return sum;
    }

    /** Các khối của một dòng, đã sắp. Trống hoặc đủ mọi khối của cấp học thì trả {@code null} (dùng chung). */
    static List<Integer> grades(String gradeLevels, String levelCode) {
        if (gradeLevels == null || gradeLevels.isBlank()) {
            return null;
        }
        TreeSet<Integer> set = new TreeSet<>();
        for (String g : gradeLevels.split(",")) {
            if (!g.isBlank()) {
                set.add(Integer.valueOf(g.trim()));
            }
        }
        int[] all = AdequacyService.LEVEL_GRADES.get(levelCode);
        if (set.isEmpty() || (all != null && Arrays.stream(all).allMatch(set::contains))) {
            return null;
        }
        return List.copyOf(set);
    }

    private static String gradeKey(SchoolLines s, Line l) {
        return s.levelCode() + "|" + grades(l.gradeLevels(), s.levelCode());
    }

    private static Sum gradeHead(SchoolLines s, Line l) {
        List<Integer> g = grades(l.gradeLevels(), s.levelCode());
        Sum sum = new Sum();
        sum.head.put("level", s.level());
        sum.head.put("name", g == null ? SHARED_GRADES
                : "Khối " + g.stream().map(String::valueOf).collect(Collectors.joining(", ")));
        int level = LEVEL_ORDER.indexOf(s.levelCode());
        // Cấp học theo thứ tự TH, THCS, THPT. Trong cấp theo khối nhỏ nhất, dòng dùng chung xuống cuối.
        sum.order = new Comparable<?>[] {level < 0 ? LEVEL_ORDER.size() : level, g == null ? Integer.MAX_VALUE : g.get(0),
                g == null ? 0 : g.size(), String.valueOf(sum.head.get("name"))};
        return sum;
    }

    private static Comparator<Sum> comparator(String group) {
        Collator vi = Collator.getInstance(Locale.forLanguageTag("vi"));
        Comparator<Sum> byName = (x, y) -> vi.compare(String.valueOf(x.head.get("name")), String.valueOf(y.head.get("name")));
        return switch (group) {
            // Dòng "Chưa gắn môn" đứng cuối.
            case "subject" -> Comparator.<Sum, Boolean>comparing(x -> NO_SUBJECT.equals(x.head.get("name")))
                    .thenComparing(byName);
            case "grade" -> AdequacyReports::compareOrder;
            // Trường đã nhập thiết bị lên trước, tỷ lệ thấp trước. Trường chưa nhập gì xuống cuối.
            default -> Comparator.<Sum, Boolean>comparing(x -> !x.hasEquipment)
                    .thenComparing(x -> x.items == 0 ? Integer.MAX_VALUE : percent(x.met, x.items))
                    .thenComparing(byName);
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compareOrder(Sum x, Sum y) {
        for (int i = 0; i < x.order.length; i++) {
            int c = ((Comparable) x.order[i]).compareTo(y.order[i]);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    private static List<ReportService.Column> columns(String group) {
        List<ReportService.Column> cols = new ArrayList<>();
        switch (group) {
            case "subject" -> cols.add(col("name", "Môn học", "text"));
            case "grade" -> {
                cols.add(col("level", "Cấp học", "text"));
                cols.add(col("name", "Khối lớp", "text"));
            }
            default -> {
                cols.add(col("code", "Mã trường", "text"));
                cols.add(col("name", "Trường", "text"));
                cols.add(col("level", "Cấp học", "text"));
            }
        }
        cols.addAll(List.of(col("required", "Số loại theo định mức", "number"),
                col("current", "Số loại hiện có", "number"), col("shortage", "Số loại thiếu", "number"),
                col("surplus", "Số loại thừa", "number"), col("met", "Số loại đủ", "number"),
                col("unknown", "Chưa tính được", "number"), col("percent", "Tỷ lệ đáp ứng (%)", "number")));
        return cols;
    }

    private static ReportService.Column col(String key, String label, String type) {
        return new ReportService.Column(key, label, type);
    }

    /** Phần trăm làm tròn. Không có loại nào phải có thì trả null. */
    static Integer percent(int part, int whole) {
        return whole == 0 ? null : Math.round(part * 100f / whole);
    }
}
