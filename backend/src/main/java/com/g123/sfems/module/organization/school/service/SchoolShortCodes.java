package com.g123.sfems.module.organization.school.service;

import com.g123.sfems.shared.exception.ConflictException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Mã hai ký tự của trường, nằm trong mã thiết bị nên chỉ cấp một lần và không tự đổi.
 * Thứ tự cấp: 01…99, A0…Z9, AA…ZZ, rồi 0A…9Z và 00, đủ 1.296 mã.
 */
public final class SchoolShortCodes {

    private static final String DIGITS = "0123456789";
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    /** Mọi mã theo đúng thứ tự cấp. */
    public static final List<String> ORDER = build();

    private SchoolShortCodes() {
    }

    private static List<String> build() {
        List<String> out = new ArrayList<>(1296);
        for (int i = 1; i < 100; i++) {
            out.add(String.format("%02d", i));
        }
        for (char a : LETTERS.toCharArray()) {
            for (char d : DIGITS.toCharArray()) {
                out.add("" + a + d);
            }
        }
        for (char a : LETTERS.toCharArray()) {
            for (char b : LETTERS.toCharArray()) {
                out.add("" + a + b);
            }
        }
        for (char d : DIGITS.toCharArray()) {
            for (char a : LETTERS.toCharArray()) {
                out.add("" + d + a);
            }
        }
        out.add("00");
        return Collections.unmodifiableList(out);
    }

    /** Lấy mã đầu tiên chưa có trong {@code taken} (chữ hoa) và thêm nó vào {@code taken}. */
    public static String next(Set<String> taken) {
        for (String c : ORDER) {
            if (!taken.contains(c)) {
                taken.add(c);
                return c;
            }
        }
        throw new ConflictException("Đã hết mã hai ký tự để cấp cho trường mới");
    }

    public static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }
}
