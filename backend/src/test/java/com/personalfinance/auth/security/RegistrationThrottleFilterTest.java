package com.personalfinance.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import tools.jackson.databind.ObjectMapper;

class RegistrationThrottleFilterTest {

    private static final int LIMIT = 3;
    private static final int PARALLEL = 20;

    @Test
    void parallelRegistrationsDoNotPassTheLimit() throws Exception {
        var limiter = new AttemptLimiter(LIMIT, Duration.ofHours(1), Duration.ofHours(1), new SlowClock());
        var filter = new RegistrationThrottleFilter(limiter, new ObjectMapper());

        try (var executor = Executors.newFixedThreadPool(PARALLEL)) {
            var results = executor.invokeAll(Collections.<Callable<Boolean>>nCopies(PARALLEL,
                    () -> filter.isOverTheLimit(new MockHttpServletRequest("POST", "/api/auth/register"))));

            var letThrough = 0;
            for (var result : results) {
                letThrough += result.get() ? 0 : 1;
            }
            assertThat(letThrough).isEqualTo(LIMIT);
        }
    }

    /** Takes a while to read, so requests in parallel overlap between one step of the limiter and the next. */
    private static final class SlowClock extends Clock {

        @Override
        public Instant instant() {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Instant.EPOCH;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }
    }
}
