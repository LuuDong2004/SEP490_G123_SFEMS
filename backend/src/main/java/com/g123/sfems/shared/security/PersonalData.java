package com.g123.sfems.shared.security;

/**
 * Che bớt dữ liệu cá nhân: số điện thoại {@code 09*****123}, email {@code n*****a@truong.edu.vn}.
 * Phải che ở máy chủ để dữ liệu đầy đủ không tới trình duyệt. Ai được xem đủ do nơi dựng phản hồi quyết định, ví dụ
 * {@code StaffResponse}.
 */
public final class PersonalData {

    private PersonalData() {
    }

    public static String phone(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String digits = value.replaceAll("\\s+", "");
        if (digits.length() <= 5) {
            return "*".repeat(digits.length());
        }
        return digits.substring(0, 2) + "*".repeat(digits.length() - 5) + digits.substring(digits.length() - 3);
    }

    public static String email(String value) {
        if (value == null || value.isBlank() || !value.contains("@")) {
            return value == null || value.isBlank() ? value : "*****";
        }
        int at = value.indexOf('@');
        String name = value.substring(0, at);
        String shown = name.length() <= 2 ? name.charAt(0) + "*"
                : name.charAt(0) + "*".repeat(Math.max(1, name.length() - 2)) + name.charAt(name.length() - 1);
        return shown + value.substring(at);
    }
}
