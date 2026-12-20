package com.nallani.login.registration.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

@Service
public class OtpServiceImpl {
    private final SecureRandom random = new SecureRandom();
    private final Cache<String, String> codes = Caffeine.newBuilder()
            .maximumSize(10_000).expireAfterWrite(Duration.ofMinutes(15)).build();

    public String generateOTP(String username) {
        String code = Integer.toString(random.nextInt(100_000, 1_000_000));
        codes.put(username, code);
        return code;
    }

    public boolean consume(String username, String code) {
        return username != null && code != null && codes.asMap().remove(username, code);
    }
}
