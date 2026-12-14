package com.g123.sfems.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Môi trường đang chạy, theo tên stack trong {@code deploy/docker-compose.yml} truyền qua {@code APP_STACK}. Trống là máy
 * dev chạy {@code bootRun}.
 * Dùng để tắt ở bản chính thức những thứ chỉ phục vụ thử nghiệm: tài khoản demo, khoá JWT mặc định, trang tài liệu API,
 * nội dung thư ghi ra log.
 */
@Component
public class DeployStack {

    public static final String PRODUCTION_STACK = "qltb_main";

    private final String stack;

    public DeployStack(@Value("${app.stack:}") String stack) {
        this.stack = stack == null ? "" : stack.trim();
    }

    /** Chạy trong một stack trên máy chủ, không phải máy dev. */
    public boolean deployed() {
        return !stack.isEmpty();
    }

    /** Bản chính thức. */
    public boolean production() {
        return PRODUCTION_STACK.equals(stack);
    }

    public String name() {
        return stack.isEmpty() ? "local" : stack;
    }
}
