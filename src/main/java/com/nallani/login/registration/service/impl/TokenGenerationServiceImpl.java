package com.nallani.login.registration.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nallani.login.registration.model.User;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class TokenGenerationServiceImpl {
    public static final Duration TOKEN_LIFETIME = Duration.ofMinutes(15);

    private record CredentialVersion(UUID userId, String fingerprint) {}

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec fingerprintKey = new SecretKeySpec(random.generateSeed(32), "HmacSHA256");
    private final Cache<CredentialVersion, String> tokens = Caffeine.newBuilder()
            .maximumSize(10_000).expireAfterWrite(TOKEN_LIFETIME).build();

    public String generateTransferIdToken(User user) {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().encodeToString(bytes);
        tokens.put(versionOf(user), token);
        return token;
    }

    public boolean consume(User user, String token) {
        return token != null && tokens.asMap().remove(versionOf(user), token);
    }

    // Keep even legacy plaintext credentials out of the cache. A late login against an old
    // credential must neither authorize an update nor replace the current credential's token.
    private CredentialVersion versionOf(User user) {
        try {
            Mac mac = Mac.getInstance(fingerprintKey.getAlgorithm());
            mac.init(fingerprintKey);
            byte[] fingerprint = mac.doFinal(user.getPassword().getBytes(UTF_8));
            return new CredentialVersion(user.getUserId(), Base64.getEncoder().encodeToString(fingerprint));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to bind the transfer token", ex);
        }
    }
}
