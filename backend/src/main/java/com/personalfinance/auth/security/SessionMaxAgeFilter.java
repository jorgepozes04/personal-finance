package com.personalfinance.auth.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Ends a session {@code maxAge} after its login, even one in constant use, which the idle timeout never ends.
 * The login handler in {@link SecurityConfig} stores the time of the login in the session.
 */
class SessionMaxAgeFilter extends OncePerRequestFilter {

    static final String LOGGED_IN_AT = "auth.loggedInAt";

    private final Duration maxAge;
    private final Clock clock;
    private final AuthenticationEntryPoint entryPoint;

    SessionMaxAgeFilter(Duration maxAge, Clock clock, AuthenticationEntryPoint entryPoint) {
        this.maxAge = maxAge;
        this.clock = clock;
        this.entryPoint = entryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(LOGGED_IN_AT) instanceof Instant loggedInAt
                && clock.instant().isAfter(loggedInAt.plus(maxAge))) {
            session.invalidate();
            SecurityContextHolder.getContextHolderStrategy().clearContext();
            entryPoint.commence(request, response, new SessionAuthenticationException("Session too old"));
            return;
        }
        chain.doFilter(request, response);
    }
}
