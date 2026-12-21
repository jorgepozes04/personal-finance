package com.personalfinance.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TimeConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TimeConfig.class);

    @Test
    void clockUsesSaoPauloByDefault() {
        runner.run(context -> assertThat(context.getBean(Clock.class).getZone())
                .isEqualTo(ZoneId.of("America/Sao_Paulo")));
    }

    @Test
    void theZoneCanBeConfigured() {
        runner.withPropertyValues("app.time-zone=UTC").run(context -> assertThat(context.getBean(Clock.class).getZone())
                .isEqualTo(ZoneId.of("UTC")));
    }

    @Test
    void lateEveningInBrazilIsStillTheLocalDay() {
        runner.run(context -> {
            var zone = context.getBean(Clock.class).getZone();
            var clock = Clock.fixed(Instant.parse("2026-12-18T01:00:00Z"), zone);

            assertThat(LocalDate.now(clock)).isEqualTo(LocalDate.of(2026, 12, 17));
        });
    }
}
