package com.g123.sfems.config;

import com.g123.sfems.module.security.auth.api.ClientIpHandshakeInterceptor;
import com.g123.sfems.module.security.auth.api.StompAuthChannelInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Kênh WebSocket (STOMP) tại {@code /ws}, dùng để đẩy thông báo từ máy chủ xuống. Không nhận tin từ client.
 *
 * <p>Broker nằm trong bộ nhớ từng node. Thông báo riêng cho người dùng vẫn tới node khác nhờ
 * {@link com.g123.sfems.shared.messaging.PostgresEventBus}, còn tin phát chung qua {@code /topic} chỉ tới client của node gửi.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** Đường dẫn bắt tay. Chạy sau nginx phải chuyển tiếp các header {@code Upgrade} và {@code Connection}. */
    public static final String ENDPOINT = "/ws";

    private final String[] allowedOrigins;
    private final StompAuthChannelInterceptor authInterceptor;

    public WebSocketConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins,
                           StompAuthChannelInterceptor authInterceptor) {
        this.allowedOrigins = allowedOrigins;
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Bắt tay WebSocket không chịu luật CORS của trình duyệt, nên danh sách nguồn ở đây là chỗ kiểm duy nhất.
        registry.addEndpoint(ENDPOINT).setAllowedOriginPatterns(allowedOrigins)
                .addInterceptors(new ClientIpHandshakeInterceptor());
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Spring chuyển /user/** về đúng phiên của người đăng ký, nên không nghe lén được thông báo của người khác.
        registry.enableSimpleBroker("/queue", "/topic");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Nơi duy nhất xác thực và kiểm quyền trên kênh này, vì bộ lọc servlet chỉ chạy lúc bắt tay.
        registration.interceptors(authInterceptor);
    }
}
