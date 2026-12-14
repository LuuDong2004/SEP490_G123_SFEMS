package com.g123.sfems.domain.catalog.facilitygroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Đọc / ghi cấp áp dụng của khối và loại CSVC, lưu dạng {@code "TH,THCS"}, trống là mọi cấp. */
public final class FacilityLevels {

    public static final List<String> ALL = List.of("TH", "THCS", "THPT");
    private static final Set<String> KNOWN = Set.copyOf(ALL);

    private FacilityLevels() {
    }

    /** Danh sách mã thành chuỗi lưu. Đủ ba cấp hoặc trống thì {@code null}, mã lạ thì ném lỗi. */
    public static String join(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        for (String code : codes) {
            if (!KNOWN.contains(code)) {
                throw new IllegalArgumentException(code);
            }
        }
        List<String> out = new ArrayList<>();
        for (String level : ALL) {
            if (codes.contains(level)) {
                out.add(level);
            }
        }
        return out.size() == ALL.size() ? null : String.join(",", out);
    }

    /** Chuỗi lưu thành danh sách mã, trống là cả ba cấp. */
    public static List<String> split(String stored) {
        if (stored == null || stored.isBlank()) {
            return ALL;
        }
        return List.of(stored.split(","));
    }

    /** Khối / loại có áp cho cấp {@code level} không. */
    public static boolean applies(String stored, String level) {
        return stored == null || stored.isBlank() || split(stored).contains(level);
    }
}
