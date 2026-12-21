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
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SessionIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "senha-segura";

    @LocalServerPort
    private int port;

    @Test
    void logsInAndIdentifiesUser() throws Exception {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        var id = register(client, "Ana", email);

        var login = login(client, email, PASSWORD);

        assertThat(login.statusCode()).isEqualTo(204);
        var setCookie = login.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("JSESSIONID=")).findFirst().orElseThrow();
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Lax");
        var me = client.get("/api/auth/me");
        assertThat(me.statusCode()).isEqualTo(200);
        var json = JSON.readTree(me.body());
        assertThat(json.get("id").asString()).isEqualTo(id);
        assertThat(json.get("name").asString()).isEqualTo("Ana");
        assertThat(json.get("email").asString()).isEqualTo(email);
        assertThat(me.body()).doesNotContain("password");
    }

    @Test
    void acceptsEmailWithDifferentCaseAndSpaces() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);

        var response = login(client, " " + email.toUpperCase() + " ", PASSWORD);

        assertThat(response.statusCode()).isEqualTo(204);
    }

    @Test
    void doesNotRevealWhetherEmailExists() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);

        var wrongPassword = login(client, email, "outra-senha");
        var unknownEmail = login(client, uniqueEmail("ghost"), PASSWORD);

        assertThat(wrongPassword.statusCode()).isEqualTo(401);
        assertThat(unknownEmail.statusCode()).isEqualTo(401);
        assertThat(wrongPassword.body()).isEqualTo(unknownEmail.body());
        assertThat(client.cookie("JSESSIONID")).isEmpty();
    }

    @Test
    void changesSessionIdOnLogin() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);
        login(client, email, PASSWORD);
        var before = client.cookie("JSESSIONID").orElseThrow().getValue();

        login(client, email, PASSWORD);

        assertThat(client.cookie("JSESSIONID").orElseThrow().getValue()).isNotEqualTo(before);
    }

    @Test
    void logoutEndsSession() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);
        login(client, email, PASSWORD);
        var oldSession = client.cookie("JSESSIONID").orElseThrow().getValue();
        var replay = new ApiClient(port);
        replay.setCookie("JSESSIONID", oldSession);
        assertThat(replay.get("/api/auth/me").statusCode()).isEqualTo(200);

        var logout = client.postForm("/api/auth/logout", Map.of());

        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(replay.get("/api/auth/me").statusCode()).isEqualTo(401);
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void canLogInAgainAfterLogout() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);
        login(client, email, PASSWORD);
        client.postForm("/api/auth/logout", Map.of());

        var again = login(client, email, PASSWORD);

        assertThat(again.statusCode()).isEqualTo(204);
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    @Test
    void logoutRequiresCsrfToken() {
        var client = new ApiClient(port);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);
        login(client, email, PASSWORD);

        var logout = client.postWithoutCsrf("/api/auth/logout");

        assertThat(logout.statusCode()).isEqualTo(403);
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(200);
    }

    @Test
    void sessionsAreIsolated() throws Exception {
        var ana = new ApiClient(port);
        var bia = new ApiClient(port);
        var anaEmail = uniqueEmail("ana");
        var biaEmail = uniqueEmail("bia");
        var anaId = register(ana, "Ana", anaEmail);
        var biaId = register(bia, "Bia", biaEmail);
        login(ana, anaEmail, PASSWORD);
        login(bia, biaEmail, PASSWORD);

        for (int i = 0; i < 3; i++) {
            assertThat(JSON.readTree(ana.get("/api/auth/me").body()).get("id").asString()).isEqualTo(anaId);
            assertThat(JSON.readTree(bia.get("/api/auth/me").body()).get("id").asString()).isEqualTo(biaId);
        }
    }

    @Test
    void protectsUnknownApiPaths() {
        var client = new ApiClient(port);
        assertThat(client.get("/api/anything").statusCode()).isEqualTo(401);
        var email = uniqueEmail("ana");
        register(client, "Ana", email);
        login(client, email, PASSWORD);

        assertThat(client.get("/api/anything").statusCode()).isEqualTo(404);
    }

    private java.net.http.HttpResponse<String> login(ApiClient client, String email, String password) {
        return client.postForm("/api/auth/login", Map.of("email", email, "password", password));
    }

    private String register(ApiClient client, String name, String email) {
        var response = client.postJson("/api/auth/register", JSON.writeValueAsString(
                Map.of("name", name, "email", email, "password", PASSWORD)));
        assertThat(response.statusCode()).isEqualTo(201);
        return JSON.readTree(response.body()).get("id").asString();
    }

    private static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }
}
