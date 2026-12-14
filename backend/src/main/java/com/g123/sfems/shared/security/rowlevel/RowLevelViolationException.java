package com.g123.sfems.shared.security.rowlevel;

/**
 * Bản ghi sau khi ghi nằm ngoài phạm vi ghi của người dùng. Trả 422 vì người dùng vẫn thấy bản ghi, chỉ giá trị mới bị
 * từ chối.
 * Câu báo chỉ nêu trường và giá trị bị từ chối, không lộ nội dung chính sách.
 */
public class RowLevelViolationException extends RuntimeException {

    private final String field;

    public RowLevelViolationException(String field) {
        this(field, null);
    }

    public RowLevelViolationException(String field, String value) {
        super(message(field, value));
        this.field = field;
    }

    private static String message(String field, String value) {
        if (field == null) {
            return "This change would put the record outside your data scope";
        }
        if (value == null) {
            return "Cannot save: your data scope does not allow \"%s\" to be empty".formatted(field);
        }
        return "Cannot save: your data scope does not allow \"%s\" to become \"%s\"".formatted(field, value);
    }

    /** Trường gây lỗi để form tô đỏ, {@code null} khi không xác định được một trường. */
    public String field() {
        return field;
    }
}
