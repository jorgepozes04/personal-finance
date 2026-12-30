package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

    @Test
    void anEmailLongerThanAnyAccountCanHaveIsNotRecorded() {
        var client = new ApiClient(port);
        var email = "a".repeat(250) + "@example.com";

        failTimes(client, email, 6);
    }

    @Test
    void parallelWrongPasswordsGetNoMoreThanTheMaximum() throws Exception {
        var email = register(new ApiClient(port));
        var clients = new ArrayList<ApiClient>();
        for (int i = 0; i < 20; i++) {
            var client = new ApiClient(port);
            client.get("/api/auth/me"); // the CSRF cookie, so the logins below send only the login
            clients.add(client);
        }
        var start = new CountDownLatch(1);
        var statuses = new ArrayList<Future<Integer>>();
        try (var executor = Executors.newFixedThreadPool(clients.size())) {
            for (var client : clients) {
                statuses.add(executor.submit(() -> {
                    start.await();
                    return login(client, email, "senha-errada").statusCode();
                }));
            }
            start.countDown();
            var counts = new ArrayList<Integer>();
            for (var status : statuses) {
                counts.add(status.get());
            }

            assertThat(counts).filteredOn(status -> status == 401).hasSize(5);
            assertThat(counts).filteredOn(status -> status == 429).hasSize(15);
        }
        assertThat(login(new ApiClient(port), email, PASSWORD).statusCode()).isEqualTo(429);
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
