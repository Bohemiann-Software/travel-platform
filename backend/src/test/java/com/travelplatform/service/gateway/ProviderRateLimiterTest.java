package com.travelplatform.service.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProviderRateLimiterTest {

    private static final Instant START = Instant.parse("2026-12-10T10:00:00Z");

    /** A clock the test can move forward. */
    private static class MutableClock extends Clock {
        private Instant now = START;

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    @DisplayName("Allows calls up to the limit, then throws with the time the window frees up")
    void blocksWhenFull() {
        MutableClock clock = new MutableClock();
        ProviderRateLimiter limiter = new ProviderRateLimiter(2, Duration.ofMinutes(1), clock);

        limiter.acquire();
        clock.advance(Duration.ofSeconds(10));
        limiter.acquire();
        clock.advance(Duration.ofSeconds(10));

        assertThatThrownBy(limiter::acquire)
                .isInstanceOfSatisfying(ProviderRateLimitException.class, ex ->
                        assertThat(ex.getRetryAfter()).isEqualTo(START.plusSeconds(60)));
    }

    @Test
    @DisplayName("Frees a slot once the oldest call leaves the window")
    void slidesWindow() {
        MutableClock clock = new MutableClock();
        ProviderRateLimiter limiter = new ProviderRateLimiter(1, Duration.ofMinutes(1), clock);

        limiter.acquire();
        clock.advance(Duration.ofSeconds(59));
        assertThatThrownBy(limiter::acquire).isInstanceOf(ProviderRateLimitException.class);

        clock.advance(Duration.ofSeconds(1));
        assertThatCode(limiter::acquire).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("A rejected call does not use up a slot")
    void rejectedCallIsNotCounted() {
        MutableClock clock = new MutableClock();
        ProviderRateLimiter limiter = new ProviderRateLimiter(1, Duration.ofMinutes(1), clock);

        limiter.acquire();
        assertThatThrownBy(limiter::acquire).isInstanceOf(ProviderRateLimitException.class);
        assertThatThrownBy(limiter::acquire).isInstanceOf(ProviderRateLimitException.class);
        clock.advance(Duration.ofMinutes(1));

        assertThatCode(limiter::acquire).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("A limit of 0 turns the limiter off")
    void zeroDisables() {
        ProviderRateLimiter limiter = new ProviderRateLimiter(0, Duration.ofMinutes(1));

        for (int i = 0; i < 100; i++) {
            limiter.acquire();
        }
    }
}
