package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

/** The limits are set here: the build gives the other tests a longer maximum age, and a .env cannot change them. */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = { "app.session.max-age=12h", "app.session.max-per-user=5" })
class SessionLimitsIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "senha-segura";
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
    void sessionEndsAfterTheMaximumAgeEvenWhenUsed() {
        var client = new ApiClient(port);
        var email = register(client);
        assertThat(login(client, email).statusCode()).isEqualTo(204);

        clock.set(NOW.plusHours(11));
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);

        clock.set(NOW.plusHours(13));
        var expired = client.get("/api/auth/me");
        assertThat(expired.statusCode()).isEqualTo(401);
        assertThat(expired.headers().firstValue("Location")).isEmpty();
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(401);

        assertThat(login(client, email).statusCode()).isEqualTo(204);
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    @Test
    void sixthLoginExpiresTheOldestSession() {
        var email = register(new ApiClient(port));
        var clients = new ArrayList<ApiClient>();
        for (int i = 0; i < 6; i++) {
            var client = new ApiClient(port);
            assertThat(login(client, email).statusCode()).isEqualTo(204);
            clients.add(client);
        }

        var oldest = clients.getFirst().get("/api/auth/me");

        assertThat(oldest.statusCode()).isEqualTo(401);
        assertThat(oldest.headers().firstValue("Location")).isEmpty();
        for (var client : clients.subList(1, clients.size())) {
            assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);
        }
    }

    @Test
    void loggingOutFreesASession() {
        var email = register(new ApiClient(port));
        var clients = new ArrayList<ApiClient>();
        for (int i = 0; i < 5; i++) {
            var client = new ApiClient(port);
            assertThat(login(client, email).statusCode()).isEqualTo(204);
            clients.add(client);
        }
        assertThat(clients.getLast().postForm("/api/auth/logout", Map.of()).statusCode()).isEqualTo(204);

        assertThat(login(new ApiClient(port), email).statusCode()).isEqualTo(204);

        assertThat(clients.getFirst().get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    private static HttpResponse<String> login(ApiClient client, String email) {
        return client.postForm("/api/auth/login", Map.of("email", email, "password", PASSWORD));
    }

    private static String register(ApiClient client) {
        var email = "ana-" + UUID.randomUUID() + "@example.com";
        var response = client.postJson("/api/auth/register", JSON.writeValueAsString(
                Map.of("name", "Ana", "email", email, "password", PASSWORD)));
        assertThat(response.statusCode()).isEqualTo(201);
        return email;
    }
}
