package com.personalfinance.auth.security;

import java.io.IOException;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import tools.jackson.databind.ObjectMapper;

/**
 * Answers 429 to a POST to {@code path} that is over its limit. It runs outside Spring MVC, so it writes the
 * {@link ProblemDetail} itself, in the shape the {@code ApiExceptionHandler} produces.
 */
abstract class ThrottleFilter extends OncePerRequestFilter {

    private final RequestMatcher matcher;
    private final String message;
    private final ObjectMapper json;

    ThrottleFilter(String path, String message, ObjectMapper json) {
        this.matcher = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path);
        this.message = message;
        this.json = json;
    }

    /** Also counts the request, where the limit is on attempts. */
    protected abstract boolean isOverTheLimit(HttpServletRequest request);

    /** Runs after a request that was let through, however it ended. */
    protected void afterRequest(HttpServletRequest request) {
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !matcher.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isOverTheLimit(request)) {
            try {
                chain.doFilter(request, response);
            } finally {
                afterRequest(request);
            }
            return;
        }
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, message);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
