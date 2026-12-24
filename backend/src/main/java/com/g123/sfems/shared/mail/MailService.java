package com.g123.sfems.shared.mail;

import com.g123.sfems.shared.security.DeployStack;
import com.g123.sfems.shared.security.PersonalData;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * Nơi gửi mọi thư của hệ thống, gồm bản HTML và bản chữ thuần dựng từ {@link MailContent}.
 * Máy chủ thư lấy từ màn Cài đặt máy chủ thư ({@link MailServer}), không đọc {@code spring.mail.*}.
 * Chưa bật gửi thư thì bản dev ghi nội dung ra log. Bản chính thức không ghi nội dung, vì thư chứa link đặt lại mật khẩu
 * và mã đăng nhập.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    /** Địa chỉ gửi dự phòng khi chưa khai địa chỉ gửi lẫn tài khoản SMTP. */
    private static final String FALLBACK_FROM = "no-reply@sfems.local";

    private final MailServer dbConfig;
    private final String subjectPrefix;
    private final DeployStack stack;

    public MailService(MailServer dbConfig,
                       @Value("${app.mail.subject-prefix:[SFEMS] }")
                       String subjectPrefix,
                       DeployStack stack) {
        this.dbConfig = dbConfig;
        this.subjectPrefix = subjectPrefix;
        this.stack = stack;
    }

    /** Đã bật gửi thư và khai máy chủ SMTP. */
    public boolean configured() {
        return dbConfig.hasDbConfig();
    }

    /**
     * Gửi thư mà người dùng đang chờ (link đặt lại mật khẩu, mã đăng nhập). Gửi lỗi thì ném exception để người dùng biết.
     */
    public void send(String to, String subject, MailContent content) {
        if (!deliver(to, subject, content) && stack.production()) {
            log.error("Gửi thư đang tắt hoặc chưa khai máy chủ thư (màn Cài đặt máy chủ thư) — thư \"{}\" tới {} KHÔNG được gửi", subject,
                    PersonalData.email(to));
        }
    }

    /** Gửi một thư, trả {@code false} khi chưa khai máy chủ thư. Gửi lỗi thì ném {@link IllegalStateException}. */
    public boolean deliver(String to, String subject, MailContent content) {
        String fullSubject = subjectPrefix + subject.replaceAll("[\\r\\n]+", " ");
        String text = MailTemplate.text(content);
        JavaMailSender mail = dbConfig.buildSender();
        if (mail == null) {
            if (!stack.production()) {
                log.warn("Gửi thư đang tắt hoặc chưa khai máy chủ thư (màn Cài đặt máy chủ thư) — thư KHÔNG được gửi.\nTới: {}\nTiêu đề: {}\n{}",
                        to, fullSubject, text);
            }
            return false;
        }
        try {
            MimeMessage message = mail.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            MailServer.Sender sender = dbConfig.sender();
            if (sender == null) {
                helper.setFrom(FALLBACK_FROM);
            } else if (sender.name() == null) {
                helper.setFrom(sender.address());
            } else {
                helper.setFrom(sender.address(), sender.name());
            }
            helper.setTo(to);
            helper.setSubject(fullSubject);
            helper.setText(text, MailTemplate.html(content));
            mail.send(message);
            return true;
        } catch (MailException | MessagingException | java.io.UnsupportedEncodingException e) {
            log.error("Gửi thư tới {} không được: {}", PersonalData.email(to), e.getMessage());
            throw new IllegalStateException("Không gửi được thư — thử lại sau hoặc liên hệ quản trị viên", e);
        }
    }

    /** Che email để người dùng vẫn nhận ra: {@code nguyenvana@truong.edu.vn} → {@code n*******a@truong.edu.vn}. */
    public static String mask(String email) {
        return email == null || !email.contains("@") ? "email của tài khoản" : PersonalData.email(email);
    }
}
