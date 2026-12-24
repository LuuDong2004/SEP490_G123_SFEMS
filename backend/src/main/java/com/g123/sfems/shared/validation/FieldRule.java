package com.g123.sfems.shared.validation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Các kiểu ô văn bản và quy tắc của từng kiểu, khai trên payload bằng {@link Text}. Cột trong database ngắn hơn mức mặc
 * định thì khai {@code max} riêng ở {@code @Text}, nếu không chuỗi dài sẽ lỗi lúc ghi.
 *
 * <p>Frontend dùng {@code frontend/src/shared/lib/field-rules.json} sinh từ enum này. Sửa ở đây thì chạy lại
 * {@code FieldRulesExportTest} với {@code UPDATE_FIELD_RULES=1}. Biểu thức chính quy phải chạy được cả trên Java và
 * JavaScript (cờ {@code u}).
 */
public enum FieldRule {

    /** Mã: không dấu, không khoảng trắng, tối đa 64 ký tự như cột mã của các bảng. */
    CODE(64, "^[A-Za-z0-9._-]*$", "chỉ gồm chữ không dấu, số, dấu chấm, gạch dưới, gạch nối", null),

    /** Số serial của nhà sản xuất. Bỏ khoảng trắng trước khi kiểm, lưu chữ hoa ({@link #normalize}). */
    SERIAL(50, "^[A-Za-z0-9./_-]*$", "chỉ gồm chữ không dấu, số, dấu chấm, gạch chéo, gạch dưới, gạch nối", "\\s"),

    /** Số hoá đơn, kể cả ký hiệu và số hoá đơn điện tử. */
    INVOICE_NO(30, "^[A-Za-z0-9/. -]*$", "chỉ gồm chữ không dấu, số, dấu / - . và khoảng trắng", null),

    /**
     * Tên của một thứ (thiết bị, phòng, trường…): có ít nhất một chữ cái, chỉ nhận dấu câu thường gặp trong tên thật như
     * "Video/clip", "Sở GD&ĐT", "TT 37/2021 + 26/2023". Chặn {@code @ # $ ^ * = < > { } [ ] | ~ ! ?}.
     */
    NAME(255, "^(?=.*\\p{L})[\\p{L}\\p{N}(\"'][\\p{L}\\p{M}\\p{N} .,:;/()'\"&+%°…–_-]*$",
            "phải có chữ cái, chỉ gồm chữ, số, khoảng trắng và các dấu , . : ; / ( ) - ' \" & + %", null),

    /** Họ tên một người. */
    PERSON_NAME(100, "^[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]*$", "chỉ gồm chữ cái, khoảng trắng, dấu nháy và gạch nối", null),

    /** Chữ ngắn một dòng: nhãn hiệu, model, người giao… */
    SHORT_TEXT(255, "^[^\\p{Cc}]*$", "không được chứa ký tự điều khiển", null),

    /** Ghi chú, lý do: nhiều dòng. */
    NOTE(500, "^[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$", "không được chứa ký tự điều khiển", null),

    /** Đoạn văn dài: mô tả chi tiết, nội dung biên bản. */
    LONG_TEXT(4000, "^[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$", "không được chứa ký tự điều khiển", null),

    ADDRESS(500, "^[^\\p{Cc}]*$", "không được chứa ký tự điều khiển", null),

    /**
     * Số văn bản: công văn, quyết định, biên bản, chứng từ, ví dụ "125/QĐ-SGDĐT", "HD123". Phải có ít nhất một chữ số.
     */
    DOC_NO(50, "^(?=.*\\p{N})[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}/._ -]*$", "phải có chữ số, chỉ gồm chữ, số và / - . _", null),

    /**
     * Lý do bắt buộc (đề xuất, trả lại, từ chối): như ghi chú nhưng phải có chữ cái, để không nhận "....." hay "@@@".
     */
    REASON(1000, "^(?=.*\\p{L})[^\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]*$", "phải có chữ, không chứa ký tự điều khiển", null),

    // Theo RFC 5321: cả địa chỉ tối đa 254 ký tự, phần trước @ tối đa 64 ký tự. Đuôi tên miền 2–6 chữ cái để chặn lỗi gõ
    // như "gmail.commmmm".
    EMAIL(254, "^$|^(?!\\.)(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}(?<!\\.)@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,6}$",
            "không đúng định dạng (vd. ten@truong.edu.vn)", null),

    /** Số điện thoại Việt Nam: sau khi bỏ khoảng trắng, chấm, gạch, ngoặc thì là 0 hoặc +84 và 9–10 chữ số. */
    PHONE(20, "^$|^(\\+84|0)[0-9]{9,10}$", "không hợp lệ (vd. 0912 345 678)", "[ .()-]"),

    /** Mã số thuế: 10 số, chi nhánh thêm -3 số. */
    TAX_CODE(14, "^$|^[0-9]{10}(-[0-9]{3})?$", "không hợp lệ (10 số, chi nhánh thêm -3 số)", null),

    USERNAME(64, "^[A-Za-z0-9._-]*$", "chỉ gồm chữ không dấu, số, dấu chấm, gạch dưới, gạch nối", null),

    URL(500, "^$|^https?://[^\\s]+$", "phải bắt đầu bằng http:// hoặc https://", null);

    private final int max;
    private final Pattern pattern;
    private final String regex;
    private final String patternMessage;
    private final String strip;

    FieldRule(int max, String regex, String patternMessage, String strip) {
        this.max = max;
        this.regex = regex;
        this.pattern = Pattern.compile(regex, Pattern.DOTALL);
        this.patternMessage = patternMessage;
        this.strip = strip;
    }

    public int max() {
        return max;
    }

    public String regex() {
        return regex;
    }

    public String patternMessage() {
        return patternMessage;
    }

    /** Các ký tự bỏ đi trước khi kiểm, {@code null} là không bỏ gì. */
    public String strip() {
        return strip;
    }

    /**
     * Lỗi của {@code value} theo kiểu này, ghép sau nhãn ô ("tối đa 255 ký tự"), {@code null} khi hợp lệ.
     * Chuỗi rỗng luôn hợp lệ, bắt buộc nhập là việc của {@code @NotBlank}.
     */
    public String violation(String value, int maxOverride) {
        return violation(value, maxOverride, 0);
    }

    /** Như {@link #violation(String, int)}, thêm độ dài tối thiểu (đếm sau khi bỏ khoảng trắng hai đầu). */
    public String violation(String value, int maxOverride, int min) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        int limit = maxOverride > 0 ? maxOverride : max;
        if (value.codePointCount(0, value.length()) > limit) {
            return "tối đa " + limit + " ký tự";
        }
        String trimmed = value.strip();
        if (min > 0 && !trimmed.isEmpty() && trimmed.codePointCount(0, trimmed.length()) < min) {
            return "tối thiểu " + min + " ký tự";
        }
        String checked = strip == null ? value : value.replaceAll(strip, "");
        // Ô chỉ có ký tự phân cách như "((((((" thì vẫn là có nhập nhưng sai, không phải để trống.
        if (checked.isEmpty()) {
            return patternMessage;
        }
        return pattern.matcher(checked).matches() ? null : patternMessage;
    }

    /** Giá trị đem lưu: số điện thoại bỏ ký tự phân cách, email chữ thường, số serial bỏ khoảng trắng và viết hoa. */
    public String normalize(String value) {
        if (value == null) {
            return null;
        }
        return switch (this) {
            case PHONE -> value.replaceAll(strip, "").replaceFirst("^\\+84", "0");
            case EMAIL -> value.toLowerCase(Locale.ROOT);
            case SERIAL -> value.replaceAll(strip, "").toUpperCase(Locale.ROOT);
            default -> value;
        };
    }
}
