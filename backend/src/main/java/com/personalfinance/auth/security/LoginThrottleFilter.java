package com.personalfinance.auth.security;

import jakarta.servlet.http.HttpServletRequest;

import tools.jackson.databind.ObjectMapper;

import com.personalfinance.user.model.Emails;

/**
 * Refuses a login for an e-mail that failed too often, before the password is checked. The key is the e-mail
 * whether or not an account has it, so the answer reveals nothing about which e-mails are registered. The
 * failures are recorded, and cleared, by the login handlers in {@link SecurityConfig}.
 */
class LoginThrottleFilter extends ThrottleFilter {

    static final String LOGIN_PATH = "/api/auth/login";
    static final String EMAIL_PARAMETER = "email";
    private static final String MESSAGE =
            "Muitas tentativas de entrar com este e-mail. Aguarde alguns minutos e tente de novo.";

    private final AttemptLimiter attempts;

    LoginThrottleFilter(AttemptLimiter attempts, ObjectMapper json) {
        super(LOGIN_PATH, MESSAGE, json);
        this.attempts = attempts;
    }

    /** The normalized e-mail of a login request, or null when it has none. */
    static String emailOf(HttpServletRequest request) {
        var email = Emails.normalize(request.getParameter(EMAIL_PARAMETER));
        return email == null || email.isEmpty() ? null : email;
    }

    @Override
    protected boolean isOverTheLimit(HttpServletRequest request) {
        var email = emailOf(request);
        return email != null && attempts.isBlocked(email);
    }
}
