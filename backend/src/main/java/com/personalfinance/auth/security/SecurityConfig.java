package com.personalfinance.auth.security;

import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import jakarta.servlet.DispatcherType;

import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties({ AuthLimits.class, SessionLimits.class })
public class SecurityConfig {

    private static final Duration HOUR = Duration.ofHours(1);

    /** Login failures per e-mail. The login filter takes and gives back attempts; the login handlers record them. */
    @Bean
    AttemptLimiter loginAttempts(AuthLimits limits, Clock clock) {
        return new AttemptLimiter(limits.loginFailures(), limits.loginWindow(), limits.loginLockout(), clock);
    }

    /** Counts each user's sessions. It hears of sessions that end through the {@link HttpSessionEventPublisher}. */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AttemptLimiter loginAttempts, AuthLimits limits,
            SessionLimits sessionLimits, SessionRegistry sessionRegistry, Clock clock, ObjectMapper json) {
        var unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        // Unlike a plain 401 handler, this rethrows internal errors, so an outage is not "wrong password".
        var failure = new AuthenticationEntryPointFailureHandler(unauthorized);
        var registrationAttempts = new AttemptLimiter(limits.registrationsPerHour(), HOUR, HOUR, clock);
        http
                .csrf(csrf -> csrf.spa())
                // An API never redirects back after login; saving the request would create a session for anonymous callers.
                .requestCache(cache -> cache.disable())
                .addFilterBefore(new LoginThrottleFilter(loginAttempts, json),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new RegistrationThrottleFilter(registrationAttempts, json),
                        UsernamePasswordAuthenticationFilter.class)
                // After the login filter, which answers every login itself, so a login replaces an old session.
                .addFilterAfter(new SessionMaxAgeFilter(sessionLimits.maxAge(), clock, unauthorized),
                        UsernamePasswordAuthenticationFilter.class)
                // The login beyond the limit ends the user's least recently used session.
                .sessionManagement(sessions -> sessions.sessionConcurrency(concurrency -> concurrency
                        .maximumSessions(sessionLimits.maxPerUser())
                        .sessionRegistry(sessionRegistry)
                        .expiredSessionStrategy(event -> unauthorized.commence(event.getRequest(),
                                event.getResponse(), new SessionAuthenticationException("Session expired")))))
                .formLogin(login -> login
                        .loginProcessingUrl(LoginThrottleFilter.LOGIN_PATH)
                        .usernameParameter(LoginThrottleFilter.EMAIL_PARAMETER)
                        .successHandler((request, response, authentication) -> {
                            var email = LoginThrottleFilter.emailOf(request);
                            if (email != null) {
                                loginAttempts.reset(email);
                            }
                            // The session already has its new id; its attributes move with it.
                            request.getSession().setAttribute(SessionMaxAgeFilter.LOGGED_IN_AT, clock.instant());
                            response.setStatus(HttpStatus.NO_CONTENT.value());
                        })
                        // Only a wrong e-mail or password counts; an internal error is rethrown and not counted.
                        .failureHandler((request, response, exception) -> {
                            var email = LoginThrottleFilter.emailOf(request);
                            if (exception instanceof BadCredentialsException && email != null) {
                                loginAttempts.recordFailure(email);
                            }
                            failure.onAuthenticationFailure(request, response, exception);
                        }))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .authorizeHttpRequests(requests -> requests
                        // Without ERROR, a 500 would be reported as 401.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(unauthorized));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
