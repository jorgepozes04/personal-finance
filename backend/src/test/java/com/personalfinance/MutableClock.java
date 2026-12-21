package com.personalfinance;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** A clock the test moves. Import {@link Configuration} to replace the application's clock. */
public class MutableClock extends Clock {

    private static final ZoneId BRAZIL = ZoneId.of("America/Sao_Paulo");

    private final ZoneId zone;
    private volatile Instant now;

    private MutableClock(Instant now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    /** {@code local} is the date and time in Brazil. */
    public void set(LocalDateTime local) {
        now = local.atZone(BRAZIL).toInstant();
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId other) {
        return new MutableClock(now, other);
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Configuration {

        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(LocalDateTime.of(2026, 12, 21, 12, 0).atZone(BRAZIL).toInstant(), BRAZIL);
        }
    }
}
