package com.g123.sfems.shared.security;

import com.g123.sfems.domain.security.user.User;
import java.time.Duration;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Cấp access token. Token không chứa vai trò hay mã quyền, quyền được {@code AuthorizationService} nạp theo từng request,
 * nên thu hồi quyền hoặc khoá tài khoản có hiệu lực ngay.
 */
@Service
public class JwtService {

    /** Tên đăng nhập. */
    public static final String CLAIM_USERNAME = "username";
    /** Phiên đăng nhập của access token. */
    public static final String CLAIM_SESSION = "sid";
    /** Loại tài khoản, dùng để chặn theo cổng trước khi kiểm quyền. */
    public static final String CLAIM_USER_TYPE = "userType";

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final AdminPortalPolicy adminPortal;

    public JwtService(JwtEncoder encoder, JwtProperties properties, AdminPortalPolicy adminPortal) {
        this.encoder = encoder;
        this.properties = properties;
        this.adminPortal = adminPortal;
    }

    /** Cấp access token cho {@code user}. {@code sub} là id người dùng, {@link CurrentUser#id()} đọc lại từ đó. */
    public String issueAccessToken(User user, Instant issuedAt) {
        return issueAccessToken(user, issuedAt, null);
    }

    /** @param sessionId phiên đăng nhập của token (claim {@code sid}) */
    public String issueAccessToken(User user, Instant issuedAt, String sessionId) {
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(accessTokenTtl(user)))
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_USERNAME, user.getUsername())
                .claim(CLAIM_USER_TYPE, user.getUserType().name());
        if (sessionId != null) {
            builder.claim(CLAIM_SESSION, sessionId);
        }
        JwtClaimsSet claims = builder.build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Số giây còn hiệu lực của token cấp lúc này cho {@code user}, trả về client ở {@code expiresIn}. */
    public long accessTokenTtlSeconds(User user) {
        return accessTokenTtl(user).toSeconds();
    }

    /** Tài khoản SYSTEM có hạn riêng ({@code app.portal.admin-access-token-ttl}). */
    private Duration accessTokenTtl(User user) {
        return adminPortal.accessTokenTtl(user.getUserType(), properties.accessTokenTtl());
    }
}
