package com.personalfinance.category;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CategoryVersionIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String STALE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";
    private static final String MISSING = "Recarregue a página e tente de novo.";

    @LocalServerPort
    private int port;

    @Test
    void editWithTheCurrentVersionSavesAndIncrementsIt() {
        var client = ApiClient.loggedIn(port);
        var created = create(client);
        assertThat(created.get("version").asLong()).isZero();
        var id = created.get("id").asString();

        var response = client.putJson("/api/categories/" + id, edit("Animais", "#112233", false, 0L));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isEqualTo(1);
        assertThat(find(client, id).get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithAnOldVersionAnswersStaleVersion() {
        var client = ApiClient.loggedIn(port);
        var id = create(client).get("id").asString();

        var first = client.putJson("/api/categories/" + id, edit("Animais", "#112233", false, 0L));
        var second = client.putJson("/api/categories/" + id, edit("Bichos", "#112233", false, 0L));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(second).get("detail").asString()).isEqualTo(STALE);
        assertThat(find(client, id).get("name").asString()).isEqualTo("Animais");
    }

    @Test
    void archivingWithAnOldVersionAnswersStaleVersion() {
        var client = ApiClient.loggedIn(port);
        var id = create(client).get("id").asString();
        client.putJson("/api/categories/" + id, edit("Animais", "#112233", false, 0L));

        var archived = client.putJson("/api/categories/" + id, edit("Pets", "#112233", true, 0L));

        assertThat(archived.statusCode()).as(archived.body()).isEqualTo(409);
        assertThat(read(archived).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(archived).get("detail").asString()).isEqualTo(STALE);
        var saved = find(client, id);
        assertThat(saved.get("name").asString()).isEqualTo("Animais");
        assertThat(saved.get("archived").asBoolean()).isFalse();
    }

    @Test
    void editWithoutVersionAnswers400() {
        var client = ApiClient.loggedIn(port);
        var id = create(client).get("id").asString();

        var response = client.putJson("/api/categories/" + id, edit("Animais", "#112233", false, null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(read(response).get("errors").get("version").asString()).isEqualTo(MISSING);
    }

    @Test
    void savingTheSameValuesKeepsTheVersion() {
        var client = ApiClient.loggedIn(port);
        var id = create(client).get("id").asString();

        var response = client.putJson("/api/categories/" + id, edit("Pets", "#ABCDEF", false, 0L));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isZero();
    }

    /** A category named Pets with the color #abcdef. */
    private static JsonNode create(ApiClient client) {
        var response = client.postJson("/api/categories",
                "{\"name\":\"Pets\",\"type\":\"EXPENSE\",\"color\":\"#abcdef\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return read(response);
    }

    private static JsonNode find(ApiClient client, String id) {
        for (var category : read(client.get("/api/categories"))) {
            if (category.get("id").asString().equals(id)) {
                return category;
            }
        }
        throw new AssertionError("No category " + id);
    }

    /** A null version leaves the field out. */
    private static String edit(String name, String color, boolean archived, Long version) {
        var body = new HashMap<String, Object>(Map.of("name", name, "color", color, "archived", archived));
        if (version != null) {
            body.put("version", version);
        }
        return JSON.writeValueAsString(body);
    }

    private static JsonNode read(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }
}
