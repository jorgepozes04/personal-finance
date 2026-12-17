package com.personalfinance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class FoundationIT {

    private static final String INSERT_USER = "INSERT INTO users (name, email, password_hash) VALUES (?, ?, ?)";

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void healthIsUp() throws IOException, InterruptedException {
        var uri = URI.create("http://localhost:" + environment.getProperty("local.server.port") + "/actuator/health");

        try (var client = HttpClient.newHttpClient()) {
            var response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"status\":\"UP\"");
        }
    }

    @Test
    @Transactional
    void emailIsUniqueIgnoringCase() {
        jdbcTemplate.update(INSERT_USER, "Ana", "ana@example.com", "hash");

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_USER, "Ana", "ANA@example.com", "hash"))
                .isInstanceOf(DuplicateKeyException.class);
    }
}
