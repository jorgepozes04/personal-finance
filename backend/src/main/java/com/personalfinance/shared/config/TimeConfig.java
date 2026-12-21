package com.personalfinance.shared.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Today" is the day in the user's zone, not the server's or UTC's. Services call {@code LocalDate.now(clock)}. */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    @Bean
    Clock clock(@Value("${app.time-zone}") ZoneId zone) {
        return Clock.system(zone);
    }
}
