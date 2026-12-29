package com.personalfinance.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.personalfinance.MutableClock;

class AttemptLimiterTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 21, 12, 0);
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final Duration LOCKOUT = Duration.ofMinutes(30);

    private final MutableClock clock = MutableClock.at(START);
    private final AttemptLimiter limiter = new AttemptLimiter(3, WINDOW, LOCKOUT, clock);

    @Test
    void blocksAfterTheMaximumWithinTheWindow() {
        limiter.recordFailure("ana");
        limiter.recordFailure("ana");
        assertThat(limiter.isBlocked("ana")).isFalse();

        clock.set(START.plusMinutes(14));
        limiter.recordFailure("ana");

        assertThat(limiter.isBlocked("ana")).isTrue();
    }

    @Test
    void unblocksAfterTheLockout() {
        failTimes("ana", 3);

        clock.set(START.plus(LOCKOUT).minusSeconds(1));
        assertThat(limiter.isBlocked("ana")).isTrue();

        clock.set(START.plus(LOCKOUT));
        assertThat(limiter.isBlocked("ana")).isFalse();
    }

    @Test
    void failuresOutsideTheWindowDoNotAdd() {
        failTimes("ana", 2);

        clock.set(START.plus(WINDOW));
        limiter.recordFailure("ana");
        limiter.recordFailure("ana");

        assertThat(limiter.isBlocked("ana")).isFalse();
        limiter.recordFailure("ana");
        assertThat(limiter.isBlocked("ana")).isTrue();
    }

    @Test
    void resetClearsTheKey() {
        failTimes("ana", 3);
        assertThat(limiter.isBlocked("ana")).isTrue();

        limiter.reset("ana");

        assertThat(limiter.isBlocked("ana")).isFalse();
        failTimes("ana", 2);
        assertThat(limiter.isBlocked("ana")).isFalse();
    }

    @Test
    void keysAreIndependent() {
        failTimes("ana", 3);
        failTimes("bia", 2);

        assertThat(limiter.isBlocked("ana")).isTrue();
        assertThat(limiter.isBlocked("bia")).isFalse();
    }

    @Test
    void keepsAtMostTenThousandKeysDroppingTheOldest() {
        failTimes("ana", 3);
        clock.set(START.plusNanos(500));
        failTimes("bia", 3);

        for (int i = 0; i < 9_999; i++) {
            clock.set(START.plusNanos(1_000 * (i + 1)));
            limiter.recordFailure("user-" + i);
        }

        assertThat(limiter.isBlocked("ana")).isFalse();
        assertThat(limiter.isBlocked("bia")).isTrue();
    }

    @Test
    void reservationsInFlightCountTowardsTheMaximum() {
        assertThat(limiter.tryReserve("ana")).isTrue();
        assertThat(limiter.tryReserve("ana")).isTrue();
        assertThat(limiter.tryReserve("ana")).isTrue();

        assertThat(limiter.tryReserve("ana")).isFalse();
        assertThat(limiter.tryReserve("bia")).isTrue();

        limiter.release("ana");
        assertThat(limiter.tryReserve("ana")).isTrue();
    }

    @Test
    void aFailureRecordedDuringTheReservationStaysAfterTheRelease() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryReserve("ana")).isTrue();
            limiter.recordFailure("ana");
            limiter.release("ana");
        }

        assertThat(limiter.isBlocked("ana")).isTrue();
        assertThat(limiter.tryReserve("ana")).isFalse();
    }

    @Test
    void releasesAndResetsKeepTheCountOfOtherReservations() {
        limiter.release("ana");
        limiter.tryReserve("ana");
        limiter.release("ana");
        limiter.release("ana");
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryReserve("ana")).isTrue();
        }

        limiter.reset("ana");

        assertThat(limiter.tryReserve("ana")).isFalse();
    }

    @Test
    void aReservationInFlightOutlivesTheWindow() {
        for (int i = 0; i < 3; i++) {
            limiter.tryReserve("ana");
        }

        clock.set(START.plus(WINDOW).plusMinutes(1));
        limiter.isBlocked("bia");

        assertThat(limiter.tryReserve("ana")).isFalse();
        limiter.release("ana");
        assertThat(limiter.tryReserve("ana")).isTrue();
    }

    private void failTimes(String key, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(key);
        }
    }
}
