package com.nallani.login.registration.service;

import com.nallani.login.registration.service.impl.JwtServiceImpl;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private static JwtServiceImpl newService() {
        return new JwtServiceImpl(Base64.getEncoder().encodeToString(Jwts.SIG.HS256.key().build().getEncoded()));
    }

    @Test
    void preservesRegistrationClaimsAndLifetime() {
        var jwt = newService();
        var claims = jwt.decodeJWT(jwt.createJWT());
        assertThat(UUID.fromString(claims.getId())).isNotNull();
        assertThat(claims.getSubject()).isEqualTo("Nallani.com");
        assertThat(claims.getIssuer()).isEqualTo("Sri");
        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()))
                .isEqualTo(Duration.ofHours(1));
    }

    @Test
    void rejectsMalformedOrForeignTokensAndShortSecrets() {
        var jwt = newService();
        assertThatThrownBy(() -> jwt.decodeJWT("invalid")).isInstanceOf(MalformedJwtException.class);
        String foreign = newService().createJWT();
        assertThatThrownBy(() -> jwt.decodeJWT(foreign)).isInstanceOf(SignatureException.class);
        assertThatThrownBy(() -> new JwtServiceImpl("YWJj")).isInstanceOf(WeakKeyException.class);
    }
}
