package com.g123.sfems.module.system.dataimport;

import java.util.List;
import java.util.Map;

/**
 * Một loại dữ liệu nhập được hàng loạt: các cột của tệp mẫu, cách đọc một dòng và cách tạo.
 * Tạo phải đi qua service của phân hệ để giữ nguyên kiểm tra trùng mã và phạm vi dòng.
 *
 * @param <R> yêu cầu tạo của phân hệ
 */
public interface ImportTarget<R> {

    /** Một cột của tệp mẫu. {@code hint} hiện ở dòng hướng dẫn dưới tiêu đề. */
    record Column(String key, String label, boolean required, String hint) {
    }

    /** Một dòng đã đọc: yêu cầu tạo, hoặc các lỗi của nó. */
    record Parsed<R>(R request, List<String> errors, String code) {
    }

    /**
     * Một giá trị ngoài mã phải duy nhất trong tệp, ví dụ số serial. {@code key} là dạng chuẩn hoá để so, {@code label} và
     * {@code value} để báo cho người dùng.
     */
    record Unique(String label, String key, String value) {
    }

    String name();

    /** Mã quyền tạo của loại dữ liệu này, để nhập hàng loạt không được nhiều hơn tạo tay. */
    String permission();

    String title();

    List<Column> columns();

    /** Đọc một dòng cho trường {@code schoolId}, khoá là {@link Column#key()}. Không ghi gì vì xem trước cũng dùng hàm này. */
    Parsed<R> parse(Map<String, String> row, Long schoolId);

    /** Mã đã có trong trường chưa. */
    boolean exists(Long schoolId, String code);

    /** Tên của mã trong câu báo trùng, ví dụ "Mã cũ". */
    default String codeLabel() {
        return "Mã";
    }

    /** Các giá trị phải duy nhất trong tệp của một dòng. Mặc định không có. */
    default List<Unique> uniques(R request) {
        return List.of();
    }

    void create(R request);
}
