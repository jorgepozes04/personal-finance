package com.personalfinance.auth.security;

import jakarta.servlet.http.HttpServletRequest;

import tools.jackson.databind.ObjectMapper;

/**
 * Limits registrations per address. Every attempt counts, before validation, so a flood of invalid requests
 * costs the same as one of valid ones.
 */
class RegistrationThrottleFilter extends ThrottleFilter {

    private static final String MESSAGE = "Muitos cadastros feitos desta rede. Tente de novo mais tarde.";

    private final AttemptLimiter attempts;

    RegistrationThrottleFilter(AttemptLimiter attempts, ObjectMapper json) {
        super("/api/auth/register", MESSAGE, json);
        this.attempts = attempts;
    }

    @Override
    protected boolean isOverTheLimit(HttpServletRequest request) {
        var address = request.getRemoteAddr();
        if (attempts.isBlocked(address)) {
            return true;
        }
        attempts.recordFailure(address);
        return false;
    }
}
