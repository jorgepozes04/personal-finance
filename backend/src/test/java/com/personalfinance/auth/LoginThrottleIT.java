package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;

/** Uses the default limits: 5 failures within 15 minutes block the e-mail for 15 minutes. */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class LoginThrottleIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "senha-segura";
    private static final String BLOCKED =
            "Muitas tentativas de entrar com este e-mail. Aguarde alguns minutos e tente de novo.";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 12, 0);

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(NOW);
    }

    @Test
    void fiveWrongPasswordsBlockTheEmail() throws Exception {
        var client = new ApiClient(port);
        var email = register(client);
        failTimes(client, email, 5);

        var response = login(client, " " + email.toUpperCase() + " ", PASSWORD);

        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        var problem = JSON.readTree(response.body());
        assertThat(problem.propertyNames()).containsExactlyInAnyOrder("title", "status", "detail");
        assertThat(problem.get("status").asInt()).isEqualTo(429);
        assertThat(problem.get("detail").asString()).isEqualTo(BLOCKED);
        assertThat(client.cookie("JSESSIONID")).isEmpty();
    }

    @Test
    void unknownEmailIsBlockedTheSameWay() throws Exception {
        var client = new ApiClient(port);
        var email = uniqueEmail();
        failTimes(client, email, 5);

        var response = login(client, email, PASSWORD);

        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(JSON.readTree(response.body()).get("detail").asString()).isEqualTo(BLOCKED);
    }

    @Test
    void anotherEmailIsNotBlocked() {
        var client = new ApiClient(port);
        var blocked = register(client);
        var other = register(client);
        failTimes(client, blocked, 5);

        assertThat(login(client, other, PASSWORD).statusCode()).isEqualTo(204);
    }

    @Test
    void successResetsTheFailures() {
        var client = new ApiClient(port);
        var email = register(client);
        failTimes(client, email, 4);
        assertThat(login(new ApiClient(port), email, PASSWORD).statusCode()).isEqualTo(204);

        failTimes(client, email, 4);

        assertThat(login(new ApiClient(port), email, PASSWORD).statusCode()).isEqualTo(204);
    }

    @Test
    void blockedEmailLogsInAfterTheLockout() {
        var client = new ApiClient(port);
        var email = register(client);
        failTimes(client, email, 5);
        clock.set(NOW.plusMinutes(14));
        assertThat(login(client, email, PASSWORD).statusCode()).isEqualTo(429);

        clock.set(NOW.plusMinutes(15));

        assertThat(login(client, email, PASSWORD).statusCode()).isEqualTo(204);
    }

    private void failTimes(ApiClient client, String email, int times) {
        for (int i = 0; i < times; i++) {
            assertThat(login(client, email, "senha-errada").statusCode()).isEqualTo(401);
        }
    }

    private static HttpResponse<String> login(ApiClient client, String email, String password) {
        return client.postForm("/api/auth/login", Map.of("email", email, "password", password));
    }

    private static String register(ApiClient client) {
        var email = uniqueEmail();
        var response = client.postJson("/api/auth/register", JSON.writeValueAsString(
                Map.of("name", "Ana", "email", email, "password", PASSWORD)));
        assertThat(response.statusCode()).isEqualTo(201);
        return email;
    }

    private static String uniqueEmail() {
        return "ana-" + UUID.randomUUID() + "@example.com";
    }
}
