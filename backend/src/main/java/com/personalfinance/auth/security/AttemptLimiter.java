package com.personalfinance.auth.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts failures per key and blocks a key that reaches {@code max} failures within {@code window}, for
 * {@code lockout} from the last of them. The window starts at a key's first failure.
 *
 * <p>The counts live in this instance's memory: they reset when the application restarts and are not shared
 * between replicas. At most {@value #MAX_KEYS} keys are kept; past that the oldest are dropped.
 */
public class AttemptLimiter {

    static final int MAX_KEYS = 10_000;

    private final int max;
    private final Duration window;
    private final Duration lockout;
    private final Clock clock;
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public AttemptLimiter(int max, Duration window, Duration lockout, Clock clock) {
        this.max = max;
        this.window = window;
        this.lockout = lockout;
        this.clock = clock;
    }

    public boolean isBlocked(String key) {
        var now = clock.instant();
        purgeExpired(now);
        var entry = entries.get(key);
        return entry != null && entry.isBlocked(now);
    }

    public void recordFailure(String key) {
        var now = clock.instant();
        purgeExpired(now);
        entries.compute(key, (k, entry) -> {
            var current = entry == null || entry.hasExpired(now) ? new Entry(now, 0, now.plus(window), false) : entry;
            var failures = current.failures() + 1;
            return failures >= max
                    ? new Entry(current.start(), failures, now.plus(lockout), true)
                    : new Entry(current.start(), failures, current.expiresAt(), false);
        });
        dropOldest();
    }

    public void reset(String key) {
        entries.remove(key);
    }

    private void purgeExpired(Instant now) {
        entries.values().removeIf(entry -> entry.hasExpired(now));
    }

    private void dropOldest() {
        while (entries.size() > MAX_KEYS) {
            entries.entrySet().stream()
                    .min(Comparator.comparing((Map.Entry<String, Entry> e) -> e.getValue().start()))
                    .ifPresent(oldest -> entries.remove(oldest.getKey(), oldest.getValue()));
        }
    }

    /** {@code expiresAt} is the end of the window or, once blocked, of the lockout. */
    private record Entry(Instant start, int failures, Instant expiresAt, boolean blocked) {

        boolean isBlocked(Instant now) {
            return blocked && !hasExpired(now);
        }

        boolean hasExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
