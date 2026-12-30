package com.personalfinance.auth.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Limits on logging in and registering, from {@code app.auth} in application.yaml. */
@ConfigurationProperties(prefix = "app.auth")
public record AuthLimits(int loginFailures, Duration loginWindow, Duration loginLockout, int registrationsPerHour) {
}
