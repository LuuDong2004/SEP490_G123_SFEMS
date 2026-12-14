package com.g123.sfems.shared.web;

import java.util.List;
import org.springframework.http.ResponseEntity;

/**
 * Phản hồi danh sách theo data provider {@code simple-rest}: body là mảng JSON, tổng số dòng ở header
 * {@code X-Total-Count}. Header này phải khai trong {@code Access-Control-Expose-Headers} ({@code WebMvcConfig}), nếu
 * không trình duyệt không đọc được và danh sách chỉ có một trang.
 */
public final class ListResponse {

    public static final String TOTAL_COUNT_HEADER = "X-Total-Count";

    private ListResponse() {
    }

    public static <T> ResponseEntity<List<T>> of(List<T> rows, long total) {
        return ResponseEntity.ok()
                .header(TOTAL_COUNT_HEADER, String.valueOf(total))
                .body(rows);
    }
}
