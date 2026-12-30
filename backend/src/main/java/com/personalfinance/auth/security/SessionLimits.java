package com.personalfinance.auth.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits on sessions, from {@code app.session} in application.yaml: how long one lasts after the login, however
 * much it is used, and how many one user may have at once.
 */
@ConfigurationProperties(prefix = "app.session")
public record SessionLimits(Duration maxAge, int maxPerUser) {
}
