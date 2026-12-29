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

    /**
     * Takes one of the key's attempts until {@link #release}, unless the key is blocked or its failures and the
     * attempts in flight already reach the maximum. Checking and taking in one step means parallel requests cannot
     * all pass the check before any of them has failed.
     */
    public boolean tryReserve(String key) {
        var now = clock.instant();
        purgeExpired(now);
        var reserved = new boolean[1];
        entries.compute(key, (k, entry) -> {
            var current = current(entry, now);
            if (current.isBlocked(now) || current.failures() + current.pending() >= max) {
                return entry == null ? null : current;
            }
            reserved[0] = true;
            return current.withPending(current.pending() + 1);
        });
        if (reserved[0]) {
            dropOldest();
        }
        return reserved[0];
    }

    /** Gives back an attempt taken by {@link #tryReserve}. Call it after {@link #recordFailure}, if it failed. */
    public void release(String key) {
        var now = clock.instant();
        entries.computeIfPresent(key, (k, entry) -> {
            var released = entry.withPending(Math.max(0, entry.pending() - 1));
            return released.isIdle(now) ? null : released;
        });
    }

    public void recordFailure(String key) {
        var now = clock.instant();
        purgeExpired(now);
        entries.compute(key, (k, entry) -> {
            var current = current(entry, now);
            var failures = current.failures() + 1;
            return failures >= max
                    ? new Entry(current.start(), failures, current.pending(), now.plus(lockout), true)
                    : new Entry(current.start(), failures, current.pending(), current.expiresAt(), false);
        });
        dropOldest();
    }

    /** Clears the failures. Attempts still in flight stay taken until released. */
    public void reset(String key) {
        var now = clock.instant();
        entries.computeIfPresent(key, (k, entry) -> entry.pending() == 0 ? null : fresh(now, entry.pending()));
    }

    /** The entry to count on: a new window when there is none or the last one ended, keeping attempts in flight. */
    private Entry current(Entry entry, Instant now) {
        if (entry == null) {
            return fresh(now, 0);
        }
        return entry.hasExpired(now) ? fresh(now, entry.pending()) : entry;
    }

    private Entry fresh(Instant now, int pending) {
        return new Entry(now, 0, pending, now.plus(window), false);
    }

    private void purgeExpired(Instant now) {
        entries.values().removeIf(entry -> entry.isIdle(now));
    }

    /** Entries with attempts in flight are kept, so a release always finds its entry. */
    private void dropOldest() {
        while (entries.size() > MAX_KEYS) {
            var oldest = entries.entrySet().stream()
                    .filter(e -> e.getValue().pending() == 0)
                    .min(Comparator.comparing((Map.Entry<String, Entry> e) -> e.getValue().start()));
            if (oldest.isEmpty()) {
                return;
            }
            entries.remove(oldest.get().getKey(), oldest.get().getValue());
        }
    }

    /**
     * {@code pending} counts the attempts in flight. {@code expiresAt} is the end of the window or, once blocked,
     * of the lockout.
     */
    private record Entry(Instant start, int failures, int pending, Instant expiresAt, boolean blocked) {

        Entry withPending(int count) {
            return new Entry(start, failures, count, expiresAt, blocked);
        }

        boolean isBlocked(Instant now) {
            return blocked && !hasExpired(now);
        }

        boolean hasExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }

        /** Nothing in flight and nothing to count: the entry can go. */
        boolean isIdle(Instant now) {
            return pending == 0 && (failures == 0 || hasExpired(now));
        }
    }
}
