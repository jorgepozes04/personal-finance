package com.personalfinance.card;

import static com.personalfinance.card.CardTestSupport.card;
import static com.personalfinance.card.CardTestSupport.read;
import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CardVersionIT {

    private static final String STALE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";
    private static final String MISSING = "Recarregue a página e tente de novo.";

    @LocalServerPort
    private int port;

    @Test
    void editWithTheCurrentVersionSavesAndIncrementsIt() {
        var client = ApiClient.loggedIn(port);
        var id = card(client, "Nubank", "5000.00", 25, 5);
        assertThat(read(client.get("/api/cards/" + id)).get("version").asLong()).isZero();

        var response = client.putJson("/api/cards/" + id, edit("Nubank", "6000", false, 0L));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isEqualTo(1);
        assertThat(read(client.get("/api/cards/" + id)).get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithAnOldVersionAnswersStaleVersion() {
        var client = ApiClient.loggedIn(port);
        var id = card(client, "Nubank", "5000.00", 25, 5);

        var first = client.putJson("/api/cards/" + id, edit("Nubank", "6000", false, 0L));
        var second = client.putJson("/api/cards/" + id, edit("Nubank", "7000", false, 0L));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(second).get("detail").asString()).isEqualTo(STALE);
        assertThat(read(client.get("/api/cards/" + id)).get("limit").asString()).isEqualTo("6000.00");
    }

    @Test
    void archivingWithAnOldVersionAnswersStaleVersion() {
        var client = ApiClient.loggedIn(port);
        var id = card(client, "Nubank", "5000.00", 25, 5);
        client.putJson("/api/cards/" + id, edit("Nubank", "6000", false, 0L));

        var archived = client.putJson("/api/cards/" + id, edit("Nubank", "5000", true, 0L));

        assertThat(archived.statusCode()).as(archived.body()).isEqualTo(409);
        assertThat(read(archived).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(client.get("/api/cards/" + id)).get("archived").asBoolean()).isFalse();
    }

    @Test
    void editWithoutVersionAnswers400() {
        var client = ApiClient.loggedIn(port);
        var id = card(client, "Nubank", "5000.00", 25, 5);

        var response = client.putJson("/api/cards/" + id, edit("Nubank", "6000", false, null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(read(response).get("errors").get("version").asString()).isEqualTo(MISSING);
    }

    @Test
    void savingTheSameValuesKeepsTheVersion() {
        var client = ApiClient.loggedIn(port);
        var id = card(client, "Nubank", "5000.00", 25, 5);

        var response = client.putJson("/api/cards/" + id, edit("Nubank", "5000", false, 0L));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isZero();
    }

    /** Closes on day 25 and is due on day 5. A null version leaves the field out. */
    private static String edit(String name, String limit, boolean archived, Long version) {
        var body = new HashMap<String, Object>(
                Map.of("name", name, "limit", limit, "closingDay", 25, "dueDay", 5, "archived", archived));
        if (version != null) {
            body.put("version", version);
        }
        return JSON.writeValueAsString(body);
    }
}
