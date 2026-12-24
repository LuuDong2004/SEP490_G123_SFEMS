package com.g123.sfems.module.security.auth.api;

import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.shared.security.CurrentUser;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Gắn header {@code X-Auth-Version} vào mọi phản hồi để giao diện biết quyền đang giữ còn đúng không.
 * Giá trị lấy từ {@code AuthorityCache} nên không tốn câu SQL.
 *
 * <p>Dùng {@link ResponseBodyAdvice} thay vì {@code HandlerInterceptor}: {@code preHandle} chạy trước khi quyền đổi,
 * còn tới {@code postHandle} phản hồi thường đã gửi nên header bị bỏ.
 */
@RestControllerAdvice
public class AuthVersionAdvice implements ResponseBodyAdvice<Object> {

    /** Phải có trong {@code Access-Control-Expose-Headers} ở {@code WebMvcConfig}, thiếu thì trình duyệt ẩn header mà không báo lỗi. */
    public static final String HEADER = "X-Auth-Version";

    private final AuthorizationService authorizationService;

    public AuthVersionAdvice(AuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  MethodParameter returnType,
                                  MediaType contentType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request,
                                  ServerHttpResponse response) {
        // API không cần đăng nhập thì không có header này.
        CurrentUser.id().ifPresent(id ->
                response.getHeaders().set(HEADER, authorizationService.versionOf(id)));

        return body;
    }
}
