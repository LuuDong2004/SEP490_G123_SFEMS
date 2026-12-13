package com.g123.sfems.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.g123.sfems.shared.security.DeployStack;
import com.g123.sfems.shared.security.JwtProperties;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/** Mã truy cập hết hạn là bị từ chối ngay (Báo cáo 5.4 SEC-03, SEC-25), không còn 60 giây lệch đồng hồ mặc định. */
class JwtExpiryTest {

    private static final String ISSUER = "sfems-test";

    private JwtEncoder encoder;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        SecurityConfig config = new SecurityConfig(new JwtProperties(JwtProperties.DEV_SECRET, ISSUER,
                Duration.ofMinutes(15), Duration.ofDays(7)), new DeployStack(""));
        SecretKey key = config.jwtSecretKey();
        encoder = config.jwtEncoder(key);
        decoder = config.jwtDecoder(key);
    }

    private String token(Instant issuedAt, Instant expiresAt, String issuer) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject("1")
                .issuedAt(issuedAt).expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void tokenStillValidIsAccepted() {
        Instant now = Instant.now();
        assertThat(decoder.decode(token(now, now.plusSeconds(30), ISSUER)).getSubject()).isEqualTo("1");
    }

    @Test
    void tokenExpiredTwoSecondsAgoIsRejected() {
        Instant now = Instant.now();
        String expired = token(now.minus(Duration.ofMinutes(15)), now.minusSeconds(2), ISSUER);
        assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tokenNotYetValidIsRejected() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ISSUER).subject("1").issuedAt(now)
                .notBefore(now.plusSeconds(5)).expiresAt(now.plusSeconds(60)).build();
        String early = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        assertThatThrownBy(() -> decoder.decode(early)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void foreignIssuerIsStillRejected() {
        Instant now = Instant.now();
        String foreign = token(now, now.plusSeconds(30), "other-service");
        assertThatThrownBy(() -> decoder.decode(foreign)).isInstanceOf(JwtValidationException.class);
    }
}
