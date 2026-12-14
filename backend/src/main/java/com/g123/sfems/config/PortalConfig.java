package com.g123.sfems.config;

import com.g123.sfems.shared.web.portal.PortalHandlerMapping;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.autoconfigure.WebMvcRegistrations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Thay bộ ánh xạ controller mặc định bằng {@link PortalHandlerMapping} để đăng ký thêm mỗi API dưới {@code /api/<cổng>/...} theo
 * loại tài khoản. {@code app.portal.legacy-api} (mặc định bật) giữ cả đường dẫn không có cổng.
 */
@Configuration
public class PortalConfig {

    @Bean
    public WebMvcRegistrations portalRegistrations(@Value("${app.portal.legacy-api:true}") boolean legacyApi) {
        return new WebMvcRegistrations() {
            @Override
            public RequestMappingHandlerMapping getRequestMappingHandlerMapping() {
                return new PortalHandlerMapping(legacyApi);
            }
        };
    }
}
