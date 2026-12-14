package com.g123.sfems.shared.validation;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá mọi chuỗi nhận qua JSON trước khi kiểm tra và lưu: đưa về Unicode NFC, bỏ ký tự vô hình (zero-width, BOM,
 * gạch mềm), bỏ khoảng trắng hai đầu. Chữ dán từ Word, PDF, web hay có các lỗi này làm tìm kiếm và kiểm trùng bị sai.
 * Chuỗi rỗng giữ nguyên, không đổi thành {@code null}, vì khi PATCH {@code null} là để nguyên còn {@code ""} là xoá.
 */
public final class TextNormalizer {

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200D\\u2060\\uFEFF\\u00AD]");

    private TextNormalizer() {
    }

    public static String normalize(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        String s = Normalizer.isNormalized(value, Normalizer.Form.NFC)
                ? value
                : Normalizer.normalize(value, Normalizer.Form.NFC);
        if (INVISIBLE.matcher(s).find()) {
            s = INVISIBLE.matcher(s).replaceAll("");
        }
        return s.strip();
    }
}
