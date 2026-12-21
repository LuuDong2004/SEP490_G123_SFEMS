package com.g123.sfems.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.authorization.AuthorizationManager;
import com.g123.sfems.shared.web.portal.Portal;
import com.g123.sfems.module.security.auth.api.AdminPortalGuard;
import com.g123.sfems.module.security.auth.service.AuthorizationService;
import com.g123.sfems.shared.security.AdminPortalPolicy;
import com.g123.sfems.shared.security.AdminPortalProperties;
import com.g123.sfems.shared.security.DeployStack;
import com.g123.sfems.shared.security.JwtProperties;
import com.g123.sfems.shared.security.JwtService;
import com.g123.sfems.shared.security.RestAuthenticationEntryPoint;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.core.convert.converter.Converter;

/**
 * Cấu hình xác thực bằng token, không giữ phiên trên máy chủ.
 *
 * <p>Không dùng cookie để xác thực nên tắt CSRF. Token chỉ cho biết người gọi là ai, quyền được {@link AuthorizationService} đọc
 * ở mỗi request nên thay đổi quyền không cần đăng nhập lại. Quyền của từng API khai bằng {@code @PreAuthorize} ngay tại API đó.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({JwtProperties.class, AdminPortalProperties.class})
public class SecurityConfig {

    private final JwtProperties properties;
    private final DeployStack stack;

    public SecurityConfig(JwtProperties properties, DeployStack stack) {
        if (properties.secret() == null
                || properties.secret().getBytes(StandardCharsets.UTF_8).length < JwtProperties.MIN_SECRET_LENGTH) {
            // Khoá ngắn dễ bị dò ra nên dừng ngay lúc khởi động.
            throw new IllegalStateException(
                    "app.security.jwt.secret must be at least %d bytes for HS256"
                            .formatted(JwtProperties.MIN_SECRET_LENGTH));
        }
        if (stack.deployed() && JwtProperties.DEV_SECRET.equals(properties.secret())) {
            // Khoá mặc định nằm trong mã nguồn. Ai có nó cũng tự ký được token của bất kỳ tài khoản nào và giải mã được mật khẩu
            // máy chủ thư. Khoá này đủ dài nên phải chặn riêng.
            throw new IllegalStateException(
                    "app.security.jwt.secret đang là giá trị mặc định trong mã nguồn — đặt APP_SECURITY_JWT_SECRET cho "
                            + stack.name());
        }
        this.properties = properties;
        this.stack = stack;
    }

    /** Chỉ cho qua token của tài khoản đúng loại của cổng (claim {@code userType}). */
    static AuthorizationManager<RequestAuthorizationContext> userType(Portal portal) {
        return (authentication, context) -> {
            Authentication auth = authentication.get();
            boolean ok = auth != null && auth.isAuthenticated()
                    && auth.getPrincipal() instanceof Jwt jwt
                    && portal.userType().name().equals(jwt.getClaimAsString(JwtService.CLAIM_USER_TYPE));
            return new AuthorizationDecision(ok);
        };
    }

    /** API không qua cổng: token đăng nhập (có phiên `sid`) bị từ chối, trừ khi bật {@code allowUsers}. */
    static AuthorizationManager<RequestAuthorizationContext> legacyApi(boolean allowUsers) {
        return (authentication, context) -> {
            Authentication auth = authentication.get();
            boolean ok = auth != null && auth.isAuthenticated()
                    && auth.getPrincipal() instanceof Jwt jwt
                    && (allowUsers || jwt.getClaimAsString(JwtService.CLAIM_SESSION) == null);
            return new AuthorizationDecision(ok);
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${app.portal.legacy-user-access:false}") boolean legacyUserAccess,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            AdminPortalPolicy adminPortal,
            AuthorizationService authorizationService) throws Exception {

        http
                // Không dùng cookie để xác thực nên không có gì để giả mạo yêu cầu từ trang khác.
                .csrf(csrf -> csrf.disable())
                // CORS khai ở WebMvcConfig.
                .cors(cors -> {})
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Yêu cầu preflight không mang token. Chặn nó thì mọi lời gọi khác nguồn đều lỗi.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Đăng nhập, gia hạn và đăng xuất phải làm được khi không có access token hợp lệ.
                        .requestMatchers("/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        // Người quên mật khẩu không có token.
                        .requestMatchers(HttpMethod.POST, "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                        // Ô "Trường" của màn đăng nhập, chỉ trả tên trường và tiền tố tài khoản.
                        .requestMatchers(HttpMethod.GET, "/api/auth/schools").permitAll()
                        // Tài liệu API mở ở mọi môi trường trừ bản chính thức, để người ngoài không xem được danh sách API quản trị.
                        // Tắt hẳn bằng APP_API_DOCS=false.
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .access((authentication, context) -> new AuthorizationDecision(!stack.production()))
                        // Trình duyệt không gắn được header Authorization khi bắt tay WebSocket. Xác thực làm ở khung CONNECT
                        // trong StompAuthChannelInterceptor, và mọi SUBSCRIBE đều được kiểm quyền.
                        .requestMatchers(WebSocketConfig.ENDPOINT + "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Mỗi cổng chỉ nhận đúng loại tài khoản của nó. Sai loại trả 403 trước khi kiểm quyền và phạm vi dòng.
                        .requestMatchers(Portal.ADMIN.pattern()).access(userType(Portal.ADMIN))
                        .requestMatchers(Portal.SO.pattern()).access(userType(Portal.SO))
                        .requestMatchers(Portal.SCHOOL.pattern()).access(userType(Portal.SCHOOL))
                        // Đăng nhập, phiên, xác thực qua email của chính mình: mọi token hợp lệ.
                        .requestMatchers("/api/auth/**").authenticated()
                        // API không qua cổng không nhận token đăng nhập của người dùng.
                        // Mở tạm bằng app.portal.legacy-user-access=true.
                        .requestMatchers("/api/**").access(legacyApi(legacyUserAccess))
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(authenticationEntryPoint))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(authenticationEntryPoint))
                // Cổng quản trị chỉ nhận IP được phép và bắt buộc xác thực hai lớp. Đặt sau AuthorizationFilter nên token đã
                // được xác thực và sai loại tài khoản đã bị chặn.
                .addFilterAfter(new AdminPortalGuard(adminPortal, authorizationService), AuthorizationFilter.class)
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .anonymous(anonymous -> anonymous.disable());

        return http.build();
    }

    /** Khoá ký token. Dùng khoá đối xứng (HS256) vì chính ứng dụng này vừa ký vừa kiểm token. */
    @Bean
    public SecretKey jwtSecretKey() {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    /** Kiểm chữ ký, hạn và nơi phát hành. Cố định thuật toán để token không tự khai được thuật toán khác, ví dụ {@code alg: none}. */
    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Kiểm issuer để không nhận token do dịch vụ khác ký bằng cùng khoá. Không cho lệch đồng hồ (Spring mặc định
        // 60 giây), hết hạn là từ chối ngay.
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(List.of(
                new JwtTimestampValidator(Duration.ZERO),
                new JwtIssuerValidator(properties.issuer()))));
        return decoder;
    }

    /**
     * Lấy quyền của người gọi. Token không mang quyền nên {@link AuthorizationService} đọc theo tài khoản ở mỗi request, nhờ đó tài
     * khoản bị khoá hoặc xoá bị từ chối mà không đợi token hết hạn.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter(AuthorizationService authorizationService) {
        Converter<Jwt, Collection<GrantedAuthority>> authorities =
                jwt -> authorizationService.authoritiesOf(jwt.getSubject(), jwt.getIssuedAt(),
                        jwt.getClaimAsString(JwtService.CLAIM_SESSION));

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        // Để Authentication.getName() trả id người dùng, khớp với CurrentUser.
        converter.setPrincipalClaimName("sub");
        return converter;
    }

    /** BCrypt với độ mạnh mặc định. Chuỗi mã hoá có ghi độ mạnh nên tăng sau này không làm hỏng mật khẩu cũ. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
