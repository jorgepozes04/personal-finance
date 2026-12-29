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
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import jakarta.servlet.DispatcherType;

import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(AuthLimits.class)
public class SecurityConfig {

    private static final Duration HOUR = Duration.ofHours(1);

    /** Login failures per e-mail. The login filter takes and gives back attempts; the login handlers record them. */
    @Bean
    AttemptLimiter loginAttempts(AuthLimits limits, Clock clock) {
        return new AttemptLimiter(limits.loginFailures(), limits.loginWindow(), limits.loginLockout(), clock);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AttemptLimiter loginAttempts, AuthLimits limits,
            Clock clock, ObjectMapper json) {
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
                .formLogin(login -> login
                        .loginProcessingUrl(LoginThrottleFilter.LOGIN_PATH)
                        .usernameParameter(LoginThrottleFilter.EMAIL_PARAMETER)
                        .successHandler((request, response, authentication) -> {
                            var email = LoginThrottleFilter.emailOf(request);
                            if (email != null) {
                                loginAttempts.reset(email);
                            }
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
