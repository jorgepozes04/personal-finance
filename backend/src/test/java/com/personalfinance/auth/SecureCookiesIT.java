package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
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

/** nginx, the only way to the API in production, says with X-Forwarded-Proto whether the browser used HTTPS. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SecureCookiesIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "senha-segura";

    @LocalServerPort
    private int port;

    @Test
    void cookiesAreSecureAndHstsIsSentBehindHttps() {
        var client = new ApiClient(port);
        // Over plain HTTP the client would not send back a Secure cookie, so it registers before the header.
        var email = register(client);
        client.withHeader("X-Forwarded-Proto", "https");

        var login = login(client, email);

        assertThat(login.statusCode()).isEqualTo(204);
        // The login also replaces the CSRF token.
        assertThat(setCookies(login, "JSESSIONID")).isNotEmpty().allMatch(cookie -> cookie.contains("; Secure"));
        assertThat(setCookies(login, "XSRF-TOKEN")).isNotEmpty().allMatch(cookie -> cookie.contains("; Secure"));
        assertThat(login.headers().firstValue("Strict-Transport-Security")).isPresent();
    }

    @Test
    void plainHttpKeepsWorkingLocally() {
        var client = new ApiClient(port);
        var email = register(client);

        var login = login(client, email);

        assertThat(login.statusCode()).isEqualTo(204);
        assertThat(setCookies(login, "JSESSIONID")).isNotEmpty().noneMatch(cookie -> cookie.contains("Secure"));
        assertThat(setCookies(login, "XSRF-TOKEN")).isNotEmpty().noneMatch(cookie -> cookie.contains("Secure"));
        assertThat(login.headers().firstValue("Strict-Transport-Security")).isEmpty();
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    private static List<String> setCookies(HttpResponse<String> response, String name) {
        return response.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith(name + "=")).toList();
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
