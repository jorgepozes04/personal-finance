package com.personalfinance.shared.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

/**
 * What a refused write leaves in the log, under the logging levels the application ships with. Logging levels outlive
 * the test contexts, so no test may lower Hibernate's JDBC error logger itself: this test would then pass without the
 * application.yaml setting it checks.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class DatabaseErrorLoggingIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Test
    void duplicateKeyLeavesNoRowValuesInTheLog(CapturedOutput output) {
        var client = new ApiClient(port);
        var name = "Nome-" + UUID.randomUUID();
        var email = "ana-" + UUID.randomUUID() + "@example.com";
        var body = JSON.writeValueAsString(Map.of("name", name, "email", email, "password", "senha-segura"));
        assertThat(client.postJson("/api/auth/register", body).statusCode()).isEqualTo(201);

        assertThat(client.postJson("/api/auth/register", body).statusCode()).isEqualTo(409);

        assertThat(output.getAll()).doesNotContain(email).doesNotContain(name);
    }
}
