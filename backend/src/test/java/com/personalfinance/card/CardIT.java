package com.personalfinance.card;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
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
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.hibernate.orm.jdbc.error=OFF") // expected duplicate-key failures
class CardIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Test
    void createsAndReadsACard() throws Exception {
        var client = ApiClient.loggedIn(port);

        var created = client.postJson("/api/cards", card("Nubank", "5000.00", 25, 5));

        assertThat(created.statusCode()).isEqualTo(201);
        var json = JSON.readTree(created.body());
        assertThat(json.get("name").asString()).isEqualTo("Nubank");
        assertThat(json.get("limit").asString()).isEqualTo("5000.00");
        assertThat(json.get("availableLimit").asString()).isEqualTo("5000.00");
        assertThat(json.get("closingDay").asInt()).isEqualTo(25);
        assertThat(json.get("dueDay").asInt()).isEqualTo(5);
        assertThat(json.get("archived").asBoolean()).isFalse();
        var read = client.get("/api/cards/" + json.get("id").asString());
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(read.body())).isEqualTo(json);
    }

    @Test
    void echoesTheLimitWithTwoDecimals() throws Exception {
        var client = ApiClient.loggedIn(port);

        var created = client.postJson("/api/cards", card("Escala", "100", 1, 2));

        assertThat(created.statusCode()).isEqualTo(201);
        var json = JSON.readTree(created.body());
        assertThat(json.get("limit").asString()).isEqualTo("100.00");
        assertThat(json.get("availableLimit").asString()).isEqualTo("100.00");
        var updated = client.putJson("/api/cards/" + json.get("id").asString(),
                update("Escala", "1E+2", 1, 2, false, 0));
        assertThat(JSON.readTree(updated.body()).get("limit").asString()).isEqualTo("100.00");
        assertThat(JSON.readTree(updated.body()).get("availableLimit").asString()).isEqualTo("100.00");
    }

    @Test
    void listsActiveCardsFirstThenByName() throws Exception {
        var client = ApiClient.loggedIn(port);
        client.postJson("/api/cards", card("Zeta", "100.00", 1, 10));
        var old = id(client.postJson("/api/cards", card("Antigo", "100.00", 1, 10)));
        client.postJson("/api/cards", card("alfa", "100.00", 1, 10));
        client.putJson("/api/cards/" + old, update("Antigo", "100.00", 1, 10, true, 0));

        var list = JSON.readTree(client.get("/api/cards").body());

        var names = new ArrayList<String>();
        list.forEach(c -> names.add(c.get("name").asString() + " " + c.get("archived").asBoolean()));
        assertThat(names).containsExactly("alfa false", "Zeta false", "Antigo true");
    }

    @Test
    void updatesArchivesAndRestores() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = id(client.postJson("/api/cards", card("Inter", "1000.00", 10, 20)));

        var updated = client.putJson("/api/cards/" + id, update("Inter Gold", "2500.50", 12, 22, true, 0));

        assertThat(updated.statusCode()).isEqualTo(200);
        var json = JSON.readTree(updated.body());
        assertThat(json.get("name").asString()).isEqualTo("Inter Gold");
        assertThat(json.get("limit").asString()).isEqualTo("2500.50");
        assertThat(json.get("closingDay").asInt()).isEqualTo(12);
        assertThat(json.get("dueDay").asInt()).isEqualTo(22);
        assertThat(json.get("archived").asBoolean()).isTrue();
        var restored = client.putJson("/api/cards/" + id, update("Inter Gold", "2500.50", 12, 22, false, 1));
        assertThat(JSON.readTree(restored.body()).get("archived").asBoolean()).isFalse();
    }

    @Test
    void validatesCreateFields() throws Exception {
        var client = ApiClient.loggedIn(port);
        var amount = "Informe um valor entre 0,01 e 9.999.999.999,99.";
        var day = "Informe um dia de 1 a 31.";

        assertError(client.postJson("/api/cards", card("", "100.00", 1, 1)), "name", "Informe um nome.");
        assertError(client.postJson("/api/cards", card("   ", "100.00", 1, 1)), "name", "Informe um nome.");
        assertError(client.postJson("/api/cards", card("a".repeat(61), "100.00", 1, 1)), "name",
                "O nome deve ter no máximo 60 caracteres.");
        assertError(client.postJson("/api/cards", card("Ok\u0000", "100.00", 1, 1)), "name",
                "Remova os caracteres inválidos.");
        assertError(client.postJson("/api/cards", "{\"limit\":\"100.00\",\"closingDay\":1,\"dueDay\":1}"), "name",
                "Informe um nome.");
        assertError(client.postJson("/api/cards", card("Ok", "0.00", 1, 1)), "limit", amount);
        assertError(client.postJson("/api/cards", card("Ok", "-5.00", 1, 1)), "limit", amount);
        assertError(client.postJson("/api/cards", card("Ok", "1.234", 1, 1)), "limit", amount);
        assertError(client.postJson("/api/cards", card("Ok", "10000000000.00", 1, 1)), "limit", amount);
        assertError(client.postJson("/api/cards", "{\"name\":\"Ok\",\"closingDay\":1,\"dueDay\":1}"), "limit", amount);
        assertError(client.postJson("/api/cards", card("Ok", "100.00", 0, 1)), "closingDay", day);
        assertError(client.postJson("/api/cards", card("Ok", "100.00", 32, 1)), "closingDay", day);
        assertError(client.postJson("/api/cards", card("Ok", "100.00", 1, 0)), "dueDay", day);
        assertError(client.postJson("/api/cards", card("Ok", "100.00", 1, 32)), "dueDay", day);
        assertError(client.postJson("/api/cards", "{\"name\":\"Ok\",\"limit\":\"100.00\"}"), "closingDay", day);
        assertError(client.postJson("/api/cards", "{\"name\":\"Ok\",\"limit\":\"100.00\",\"closingDay\":1}"), "dueDay",
                day);
        assertThat(client.postJson("/api/cards", "{\"name\":").statusCode()).isEqualTo(400);
        assertThat(client.postJson("/api/cards", card("a".repeat(60), "9999999999.99", 31, 31)).statusCode())
                .isEqualTo(201);
    }

    @Test
    void validatesUpdateFields() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = id(client.postJson("/api/cards", card("Base", "100.00", 1, 2)));
        var path = "/api/cards/" + id;

        assertError(client.putJson(path, update("", "100.00", 1, 2, false, 0)), "name", "Informe um nome.");
        assertError(client.putJson(path, update("a".repeat(61), "100.00", 1, 2, false, 0)), "name",
                "O nome deve ter no máximo 60 caracteres.");
        assertError(client.putJson(path, update("Ok", "0", 1, 2, false, 0)), "limit",
                "Informe um valor entre 0,01 e 9.999.999.999,99.");
        assertError(client.putJson(path, update("Ok", "100.00", 0, 2, false, 0)), "closingDay",
                "Informe um dia de 1 a 31.");
        assertError(client.putJson(path, update("Ok", "100.00", 1, 32, false, 0)), "dueDay",
                "Informe um dia de 1 a 31.");
        assertError(client.putJson(path, card("Ok", "100.00", 1, 2)), "archived",
                "Informe se o cartão está arquivado.");
        assertThat(JSON.readTree(client.get(path).body()).get("name").asString()).isEqualTo("Base");
    }

    @Test
    void namesAreUniquePerUserIgnoringCase() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        assertThat(ana.postJson("/api/cards", card("Nubank", "100.00", 1, 2)).statusCode()).isEqualTo(201);

        var duplicate = ana.postJson("/api/cards", card(" nubank ", "100.00", 1, 2));

        assertError(duplicate, "name", "Já existe um cartão com este nome.");
        assertThat(bia.postJson("/api/cards", card("nubank", "100.00", 1, 2)).statusCode()).isEqualTo(201);
    }

    @Test
    void renamingToAnExistingNameIsRefusedButChangingOwnCaseWorks() throws Exception {
        var client = ApiClient.loggedIn(port);
        client.postJson("/api/cards", card("Nubank", "100.00", 1, 2));
        var id = id(client.postJson("/api/cards", card("Inter", "100.00", 1, 2)));

        assertError(client.putJson("/api/cards/" + id, update("NUBANK", "100.00", 1, 2, false, 0)), "name",
                "Já existe um cartão com este nome.");
        assertThat(client.putJson("/api/cards/" + id, update("INTER", "100.00", 1, 2, false, 0)).statusCode())
                .isEqualTo(200);
    }

    @Test
    void deletesACardWithoutPurchases() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = id(client.postJson("/api/cards", card("Temp", "100.00", 1, 2)));

        var deleted = client.delete("/api/cards/" + id);

        assertThat(deleted.statusCode()).isEqualTo(204);
        var after = client.get("/api/cards/" + id);
        assertThat(after.statusCode()).isEqualTo(404);
        assertThat(JSON.readTree(after.body()).get("detail").asString()).isEqualTo("Cartão não encontrado.");
        assertThat(JSON.readTree(client.get("/api/cards").body())).isEmpty();
    }

    @Test
    void unknownCardAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var path = "/api/cards/" + UUID.randomUUID();

        assertThat(client.get(path).statusCode()).isEqualTo(404);
        assertThat(client.putJson(path, update("X", "100.00", 1, 2, false, 0)).statusCode()).isEqualTo(404);
        assertThat(client.delete(path).statusCode()).isEqualTo(404);
    }

    @Test
    void usersNeverSeeOrChangeEachOthersCards() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var id = id(ana.postJson("/api/cards", card("Da Ana", "100.00", 1, 2)));
        var path = "/api/cards/" + id;

        assertThat(JSON.readTree(bia.get("/api/cards").body())).isEmpty();
        assertThat(bia.get(path).statusCode()).isEqualTo(404);
        assertThat(bia.putJson(path, update("Invadido", "1.00", 3, 4, true, 0)).statusCode()).isEqualTo(404);
        assertThat(bia.delete(path).statusCode()).isEqualTo(404);
        var unchanged = JSON.readTree(ana.get(path).body());
        assertThat(unchanged.get("name").asString()).isEqualTo("Da Ana");
        assertThat(unchanged.get("limit").asString()).isEqualTo("100.00");
        assertThat(unchanged.get("archived").asBoolean()).isFalse();
    }

    @Test
    void requiresSession() {
        var anonymous = new ApiClient(port);
        var path = "/api/cards/" + UUID.randomUUID();

        assertThat(anonymous.get("/api/cards").statusCode()).isEqualTo(401);
        assertThat(anonymous.get(path).statusCode()).isEqualTo(401);
        assertThat(anonymous.postJson("/api/cards", card("X", "100.00", 1, 2)).statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson(path, update("X", "100.00", 1, 2, false, 0)).statusCode()).isEqualTo(401);
        assertThat(anonymous.delete(path).statusCode()).isEqualTo(401);
    }

    private static String id(HttpResponse<String> created) throws Exception {
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        return JSON.readTree(created.body()).get("id").asString();
    }

    private static void assertError(HttpResponse<String> response, String field, String message) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var error = JSON.readTree(response.body()).get("errors").get(field);
        assertThat(error).as(response.body()).isNotNull();
        assertThat(error.asString()).isEqualTo(message);
    }

    private static String card(String name, String limit, int closingDay, int dueDay) {
        return JSON.writeValueAsString(
                Map.of("name", name, "limit", limit, "closingDay", closingDay, "dueDay", dueDay));
    }

    /** {@code version} is the version of the card the form loaded. */
    private static String update(String name, String limit, int closingDay, int dueDay, boolean archived,
            long version) {
        return JSON.writeValueAsString(Map.of("name", name, "limit", limit, "closingDay", closingDay, "dueDay",
                dueDay, "archived", archived, "version", version));
    }
}
