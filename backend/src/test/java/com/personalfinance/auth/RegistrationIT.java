package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.hibernate.orm.jdbc.error=OFF") // expected duplicate-key failures
class RegistrationIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsAccount() throws Exception {
        var client = new ApiClient(port);
        var email = uniqueEmail();

        var response = client.postJson("/api/auth/register", body("Ana", email, "senha-segura"));

        assertThat(response.statusCode()).isEqualTo(201);
        var json = JSON.readTree(response.body());
        assertThat(json.has("id")).isTrue();
        assertThat(json.get("name").asString()).isEqualTo("Ana");
        assertThat(json.get("email").asString()).isEqualTo(email);
        assertThat(response.body()).doesNotContain("password");
        var hash = jdbcTemplate.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).startsWith("{bcrypt}");
        assertThat(client.cookie("JSESSIONID")).isEmpty();
        assertThat(client.get("/api/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void normalizesNameAndEmail() {
        var client = new ApiClient(port);
        var id = UUID.randomUUID();

        var response = client.postJson("/api/auth/register", body(" Ana ", " Ana-" + id + "@Example.com ", "senha-segura"));

        assertThat(response.statusCode()).isEqualTo(201);
        var row = jdbcTemplate.queryForMap("SELECT name, email FROM users WHERE email = ?",
                "ana-" + id + "@example.com");
        assertThat(row).containsEntry("name", "Ana").containsEntry("email", "ana-" + id + "@example.com");
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        var client = new ApiClient(port);
        var email = uniqueEmail();
        var first = client.postJson("/api/auth/register", body("Ana", email, "senha-segura"));
        assertThat(first.statusCode()).isEqualTo(201);

        var response = client.postJson("/api/auth/register", body("Ana", email.toUpperCase(), "senha-segura"));

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(JSON.readTree(response.body()).get("detail").asString())
                .isEqualTo("Já existe uma conta com este e-mail.");
    }

    @Test
    void reportsInvalidFields() throws Exception {
        var client = new ApiClient(port);

        var response = client.postJson("/api/auth/register", body("", "ana", "1234567"));

        assertThat(response.statusCode()).isEqualTo(400);
        JsonNode errors = JSON.readTree(response.body()).get("errors");
        assertThat(errors.propertyNames()).containsExactlyInAnyOrder("name", "email", "password");
    }

    @Test
    void rejectsPasswordAboveBcryptLimit() throws Exception {
        var client = new ApiClient(port);

        var response = client.postJson("/api/auth/register", body("Ana", uniqueEmail(), "ç".repeat(40)));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).get("errors").get("password").asString())
                .isEqualTo("A senha é longa demais.");
    }

    @Test
    void rejectsTrivialPasswordsOnThePasswordField() throws Exception {
        var client = new ApiClient(port);
        var email = uniqueEmail();

        var spaces = client.postJson("/api/auth/register", body("Ana", email, "         "));
        var sameAsEmail = client.postJson("/api/auth/register", body("Ana", email, email.toUpperCase()));

        assertThat(spaces.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(spaces.body()).get("errors").get("password").asString())
                .isEqualTo("A senha não pode ter só espaços.");
        assertThat(sameAsEmail.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(sameAsEmail.body()).get("errors").get("password").asString())
                .isEqualTo("A senha não pode ser igual ao e-mail.");
    }

    @Test
    void rejectsControlCharactersInName() throws Exception {
        var client = new ApiClient(port);

        var response = client.postJson("/api/auth/register", body("A\u0000na", uniqueEmail(), "senha-segura"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).get("errors").get("name").asString())
                .isEqualTo("Remova os caracteres inválidos.");
        var trailing = client.postJson("/api/auth/register", body("Ana\u0000", uniqueEmail(), "senha-segura"));
        assertThat(trailing.statusCode()).isEqualTo(400);
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        var client = new ApiClient(port);

        var response = client.postJson("/api/auth/register", "{\"name\":");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).get("detail").asString())
                .isEqualTo("Não foi possível ler os dados enviados.");
    }

    @Test
    void requiresCsrfToken() {
        var response = new ApiClient(port).postWithoutCsrf("/api/auth/register");

        assertThat(response.statusCode()).isEqualTo(403);
    }

    private static String uniqueEmail() {
        return "ana-" + UUID.randomUUID() + "@example.com";
    }

    private static String body(String name, String email, String password) {
        return JSON.writeValueAsString(java.util.Map.of("name", name, "email", email, "password", password));
    }
}
