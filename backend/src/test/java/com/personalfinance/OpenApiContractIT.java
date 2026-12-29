package com.personalfinance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The committed {@code openapi.json} is the contract the frontend types are generated from.
 * Regenerate it with {@code ./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true}.
 */
@Import({ TestcontainersConfiguration.class, OpenApiTestConfiguration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "springdoc.writer-with-order-by-keys=true")
class OpenApiContractIT {

    private static final Path COMMITTED = Path.of("openapi.json");
    private static final ObjectMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    @LocalServerPort
    private int port;

    @Test
    void matchesCommittedContract() throws IOException {
        var generated = (ObjectNode) JSON.readTree(fetchDocument());
        // The server URL comes from the request (here a random port), so it is not part of the contract.
        // springdoc adds it per request, after the customizers, so it is removed here.
        generated.remove("servers");

        if (Boolean.getBoolean("openapi.update")) {
            var text = JSON.writeValueAsString(generated).replace("\r\n", "\n") + "\n";
            Files.writeString(COMMITTED, text, StandardCharsets.UTF_8);
            return;
        }

        assertThat(COMMITTED).as("Run ./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true").exists();
        var committed = JSON.readTree(Files.readString(COMMITTED, StandardCharsets.UTF_8));
        assertThat(generated)
                .as("openapi.json is outdated. Regenerate it with: ./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true")
                .isEqualTo(committed);
    }

    private String fetchDocument() {
        var client = new ApiClient(port);
        var email = "contract-" + UUID.randomUUID() + "@example.com";
        var register = client.postJson("/api/auth/register",
                JSON.writeValueAsString(Map.of("name", "Contract", "email", email, "password", "senha-segura")));
        assertThat(register.statusCode()).isEqualTo(201);
        var login = client.postForm("/api/auth/login", Map.of("email", email, "password", "senha-segura"));
        assertThat(login.statusCode()).isEqualTo(204);

        var response = client.get("/v3/api-docs");
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }
}
