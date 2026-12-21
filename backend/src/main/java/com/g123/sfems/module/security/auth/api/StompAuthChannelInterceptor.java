package com.g123.sfems.module.security.auth.api;

import com.g123.sfems.domain.security.user.User;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.module.security.auth.service.AuthorityCache;
import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.module.security.user.service.UserService;
import com.g123.sfems.shared.data.rls.RowSecurityDataSource;
import com.g123.sfems.shared.security.AdminAccessDeniedException;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import com.g123.sfems.shared.security.JwtService;
import java.util.Collection;
import java.util.Map;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Xác thực và phân quyền cho kênh STOMP {@code /ws}. Bộ lọc HTTP chỉ chạy lúc bắt tay, nên mọi khung sau đó chỉ được
 * kiểm ở lớp này.
 *
 * <p>Token gửi trong khung CONNECT vì WebSocket của trình duyệt không đặt được header Authorization, còn để trên URL thì
 * token lọt vào log.
 *
 * <p>Kết nối sống nhiều giờ trong khi token chỉ 15 phút. Vì vậy {@code Principal} chỉ cho biết là ai, còn quyền thì mỗi
 * lần SUBSCRIBE và mỗi tin gửi đi ({@code NotificationPublisher}) đều hỏi lại {@code AuthorityCache}.
 */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER = "Bearer ";

    /** Tiền tố hàng đợi riêng của từng phiên. Nhờ nó một kết nối không đọc được tin của người khác khi đoán địa chỉ. */
    private static final String USER_PREFIX = "/user";

    private final JwtDecoder jwtDecoder;
    private final AuthorizationService authorizationService;
    private final AdminPortalPolicy adminPortal;
    private final UserService users;

    public StompAuthChannelInterceptor(JwtDecoder jwtDecoder, AuthorizationService authorizationService,
            AdminPortalPolicy adminPortal, @Lazy UserService users) {
        this.adminPortal = adminPortal;
        this.users = users;
        this.jwtDecoder = jwtDecoder;
        this.authorizationService = authorizationService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            // Heartbeat hoặc khung do bộ xử lý giao thức tự sinh.
            return message;
        }

        switch (accessor.getCommand()) {
            case CONNECT -> authenticate(accessor);
            case SUBSCRIBE -> authorizeSubscription(accessor);
            case SEND -> throw new MessageDeliveryException(
                    // Máy chủ không nhận tin nào từ client. Phải chặn ở đây, nếu không broker sẽ chuyển tiếp tin cho người khác.
                    "This connection does not accept messages");
            default -> {
                // DISCONNECT, UNSUBSCRIBE, ACK, NACK: không cần kiểm.
            }
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader(AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER)) {
            throw new MessageDeliveryException("Not signed in");
        }

        Jwt token;
        try {
            token = jwtDecoder.decode(header.substring(BEARER.length()));
        } catch (JwtException e) {
            // Không nói rõ token hết hạn hay sai chữ ký, để không gợi ý cho người dò. Client tự làm mới token rồi nối lại.
            throw new MessageDeliveryException("Not signed in");
        }

        Collection<GrantedAuthority> authorities = resolve(token.getSubject());
        requireAdminIp(token, accessor);

        // Tên của principal phải là id người dùng vì convertAndSendToUser so theo tên này.
        accessor.setUser(new JwtAuthenticationToken(token, authorities, token.getSubject()));
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null) {
            throw new MessageDeliveryException("Not signed in");
        }

        String destination = accessor.getDestination();
        String required = permissionFor(destination);

        if (SELF.equals(required)) {
            // Quyền của chính mình: chỉ cần đã đăng nhập, giống /api/auth/* bên HTTP.
            return;
        }
        if (required == null) {
            throw new MessageDeliveryException("Unknown destination");
        }
        if (secondFactorMissing(accessor)) {
            // Cùng luật với AdminPortalGuard: tài khoản quản trị chưa bật xác thực qua email chỉ được phần của mình.
            throw new MessageDeliveryException(AdminAccessDeniedException.MFA_MESSAGE);
        }

        // Hỏi lại quyền hiện tại, không dùng quyền lúc CONNECT.
        boolean allowed = resolve(accessor.getUser().getName()).stream()
                .anyMatch(granted -> required.equals(granted.getAuthority()));

        if (!allowed) {
            throw new MessageDeliveryException("You do not have the %s permission".formatted(required));
        }
    }

    /** Đánh dấu kênh chỉ cần đăng nhập. Không phải mã quyền. */
    private static final String SELF = "auth";

    /**
     * Mã quyền cần có để nghe một kênh: {@code /user/queue/notifications} cần {@code notifications:read}, giống API cùng tên.
     * Riêng {@code /user/queue/auth} chỉ cần đã đăng nhập.
     */
    static String permissionFor(String destination) {
        if (destination == null) {
            return null;
        }

        String path = destination.startsWith(USER_PREFIX)
                ? destination.substring(USER_PREFIX.length())
                : destination;

        // "/queue/notifications" -> ["", "queue", "notifications"]
        String[] segments = path.split("/");
        if (segments.length < 3 || segments[2].isBlank()) {
            return null;
        }
        return SELF.equals(segments[2]) ? SELF : segments[2] + ":read";
    }

    /**
     * Tài khoản quản trị chỉ kết nối được từ IP được phép: danh sách chung của khu quản trị và IP riêng của người đó
     * ({@code user_systems.allowed_ips}), cùng luật với đăng nhập. Chỉ kiểm ở CONNECT.
     */
    private void requireAdminIp(Jwt token, StompHeaderAccessor accessor) {
        if (!UserType.SYSTEM.name().equals(token.getClaimAsString(JwtService.CLAIM_USER_TYPE))) {
            return;
        }
        Map<String, Object> attributes = accessor.getSessionAttributes();
        String ip = attributes == null ? null : (String) attributes.get(ClientIpHandshakeInterceptor.CLIENT_IP);
        User user;
        try {
            user = RowSecurityDataSource.unscoped(() -> users.get(Long.parseLong(token.getSubject())));
        } catch (RuntimeException e) {
            throw new MessageDeliveryException("This account is no longer active");
        }
        if (!adminPortal.ipAllowed(user, ip)) {
            throw new MessageDeliveryException(AdminAccessDeniedException.ip().getMessage());
        }
    }

    private boolean secondFactorMissing(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof JwtAuthenticationToken token)) {
            return false;
        }
        if (!UserType.SYSTEM.name().equals(token.getToken().getClaimAsString(JwtService.CLAIM_USER_TYPE))) {
            return false;
        }
        boolean secondFactor;
        try {
            secondFactor = authorizationService.entryOf(Long.parseLong(token.getName()))
                    .map(AuthorityCache.Entry::secondFactor).orElse(false);
        } catch (NumberFormatException e) {
            return true;
        }
        return adminPortal.secondFactorMissing(UserType.SYSTEM, secondFactor);
    }

    private Collection<GrantedAuthority> resolve(String subject) {
        try {
            return authorizationService.authoritiesOf(subject);
        } catch (RuntimeException e) {
            // Tài khoản bị khoá hoặc bị xoá khi kết nối đang mở.
            throw new MessageDeliveryException("This account is no longer active");
        }
    }
}
