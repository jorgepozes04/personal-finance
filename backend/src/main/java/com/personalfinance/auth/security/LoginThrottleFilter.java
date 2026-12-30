package com.personalfinance.auth.security;

import jakarta.servlet.http.HttpServletRequest;

import tools.jackson.databind.ObjectMapper;

import com.personalfinance.user.model.Emails;

/**
 * Refuses a login for an e-mail that failed too often, before the password is checked. The key is the e-mail
 * whether or not an account has it, so the answer reveals nothing about which e-mails are registered.
 *
 * <p>Each login takes one of the e-mail's attempts while its password is checked, so parallel logins cannot get
 * past the limit. The login handlers in {@link SecurityConfig} record the failure or clear the e-mail; the attempt
 * is given back afterwards, also when the check ended in an internal error, which counts as no failure.
 */
class LoginThrottleFilter extends ThrottleFilter {

    static final String LOGIN_PATH = "/api/auth/login";
    static final String EMAIL_PARAMETER = "email";
    /** As registration allows: no account has a longer e-mail. */
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final String MESSAGE =
            "Muitas tentativas de entrar com este e-mail. Aguarde alguns minutos e tente de novo.";

    private final AttemptLimiter attempts;

    LoginThrottleFilter(AttemptLimiter attempts, ObjectMapper json) {
        super(LOGIN_PATH, MESSAGE, json);
        this.attempts = attempts;
    }

    /**
     * The normalized e-mail of a login request, or null when it has none or one no account can have. A key is
     * kept for minutes, so its size must be bounded.
     */
    static String emailOf(HttpServletRequest request) {
        var email = Emails.normalize(request.getParameter(EMAIL_PARAMETER));
        return email == null || email.isEmpty() || email.length() > MAX_EMAIL_LENGTH ? null : email;
    }

    @Override
    protected boolean isOverTheLimit(HttpServletRequest request) {
        var email = emailOf(request);
        return email != null && !attempts.tryReserve(email);
    }

    @Override
    protected void afterRequest(HttpServletRequest request) {
        var email = emailOf(request);
        if (email != null) {
            attempts.release(email);
        }
    }
}
