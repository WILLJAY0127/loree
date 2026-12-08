package com.loree.mvp.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRateLimiterTest {

    private final LoginRateLimiter limiter = new LoginRateLimiter(
            Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC));

    @Test
    void fiveFailuresBlockFurtherAttempts() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.isBlocked("127.0.0.1")).isFalse();
            limiter.recordFailure("127.0.0.1");
        }
        assertThat(limiter.isBlocked("127.0.0.1")).isTrue();
        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void successfulLoginResetsFailures() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("127.0.0.1");
        }
        limiter.reset("127.0.0.1");

        assertThat(limiter.isBlocked("127.0.0.1")).isFalse();
    }
}
