package com.g123.sfems.config;

import com.g123.sfems.module.security.auth.api.AuthVersionAdvice;
import com.g123.sfems.shared.web.ListResponse;
import com.g123.sfems.shared.web.RequestThrottle;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import com.g123.sfems.module.system.activity.ActivityLogInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Cấu hình CORS và các interceptor cho API. */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;
    private final ActivityLogInterceptor activityLog;
    private final RequestThrottle throttle;

    public WebMvcConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins,
            ActivityLogInterceptor activityLog, RequestThrottle throttle) {
        this.allowedOrigins = allowedOrigins;
        this.activityLog = activityLog;
        this.throttle = throttle;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Chặn quá tải trước, để request bị trả 429 không vào nhật ký hoạt động.
        registry.addInterceptor(throttle).addPathPatterns("/api/**");
        registry.addInterceptor(activityLog).addPathPatterns("/api/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                // Trình duyệt ẩn các header này nếu không khai: tổng số dòng, phiên bản quyền, tên tệp tải về, thời gian chờ khi bị 429.
                .exposedHeaders(ListResponse.TOTAL_COUNT_HEADER, AuthVersionAdvice.HEADER, "Content-Disposition", "Retry-After")
                .maxAge(3600);
    }
}
