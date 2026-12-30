package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "app.auth.registrations-per-hour=2")
class RegistrationLimitIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Test
    void theThirdRegistrationFromTheSameAddressIsRefused() throws Exception {
        var client = new ApiClient(port);
        // An invalid attempt counts too, or a flood of them would cost nothing.
        assertThat(register(client, "").statusCode()).isEqualTo(400);
        assertThat(register(client, "senha-segura").statusCode()).isEqualTo(201);

        var response = register(new ApiClient(port), "senha-segura");

        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        var problem = JSON.readTree(response.body());
        assertThat(problem.propertyNames()).containsExactlyInAnyOrder("title", "status", "detail");
        assertThat(problem.get("status").asInt()).isEqualTo(429);
        assertThat(problem.get("detail").asString())
                .isEqualTo("Muitos cadastros feitos desta rede. Tente de novo mais tarde.");
    }

    @Test
    void behindTheProxyTheClientsAddressIsCounted() {
        // localhost is a trusted proxy, so X-Forwarded-For names the client, as nginx does in production.
        var first = new ApiClient(port).withHeader("X-Forwarded-For", "203.0.113.9");
        assertThat(register(first, "senha-segura").statusCode()).isEqualTo(201);
        assertThat(register(first, "senha-segura").statusCode()).isEqualTo(201);
        assertThat(register(first, "senha-segura").statusCode()).isEqualTo(429);

        var second = new ApiClient(port).withHeader("X-Forwarded-For", "203.0.113.10");

        assertThat(register(second, "senha-segura").statusCode()).isEqualTo(201);
    }

    private static java.net.http.HttpResponse<String> register(ApiClient client, String password) {
        var email = "ana-" + UUID.randomUUID() + "@example.com";
        return client.postJson("/api/auth/register", JSON.writeValueAsString(
                Map.of("name", "Ana", "email", email, "password", password)));
    }
}
