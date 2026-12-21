package com.g123.sfems.shared.mail;

import java.util.ArrayList;
import java.util.List;

/**
 * Nội dung một thư theo khung {@link MailTemplate}. Trừ tiêu đề, các phần đều tuỳ chọn.
 * Nội dung là chữ thuần, khung tự escape HTML.
 *
 * <pre>{@code
 * MailContent.titled("Đặt lại mật khẩu")
 * .paragraph("Có yêu cầu đặt lại mật khẩu cho tài khoản " + username + ".")
 * .action("Đặt mật khẩu mới", link)
 * }</pre>
 */
public record MailContent(String label, String title, List<String> paragraphs, String code, String actionLabel,
        String actionUrl, String note, Tone tone) {

    /** Màu nhấn của tiêu đề theo mức độ của thông báo. */
    public enum Tone { INFO, SUCCESS, WARNING, ERROR }

    public MailContent {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Thư phải có tiêu đề");
        }
        paragraphs = paragraphs == null ? List.of() : List.copyOf(paragraphs);
        tone = tone == null ? Tone.INFO : tone;
    }

    public static MailContent titled(String title) {
        return new MailContent(null, title, List.of(), null, null, null, null, Tone.INFO);
    }

    public MailContent label(String value) {
        return new MailContent(value, title, paragraphs, code, actionLabel, actionUrl, note, tone);
    }

    /** Thêm một đoạn, {@code null} hoặc rỗng thì bỏ qua. */
    public MailContent paragraph(String text) {
        if (text == null || text.isBlank()) {
            return this;
        }
        List<String> next = new ArrayList<>(paragraphs);
        next.add(text);
        return new MailContent(label, title, next, code, actionLabel, actionUrl, note, tone);
    }

    /** Mã đăng nhập một lần, hiện chữ to. */
    public MailContent code(String value) {
        return new MailContent(label, title, paragraphs, value, actionLabel, actionUrl, note, tone);
    }

    public MailContent action(String buttonLabel, String url) {
        return new MailContent(label, title, paragraphs, code, buttonLabel, url, note, tone);
    }

    public MailContent note(String value) {
        return new MailContent(label, title, paragraphs, code, actionLabel, actionUrl, value, tone);
    }

    public MailContent tone(Tone value) {
        return new MailContent(label, title, paragraphs, code, actionLabel, actionUrl, note, value);
    }
}
