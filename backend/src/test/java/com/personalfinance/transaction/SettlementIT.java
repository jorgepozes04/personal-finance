package com.personalfinance.transaction;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.transaction.TransactionTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.get;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static com.personalfinance.transaction.TransactionTestSupport.today;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SettlementIT {

    private static final String FUTURE_MESSAGE = "A data não pode estar no futuro.";

    @LocalServerPort
    private int port;

    @Test
    void settlingSetsStatusAndDate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = pending(client);

        var response = client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(read(response).get("status").asString()).isEqualTo("SETTLED");
        assertThat(read(response).get("settledOn").asString()).isEqualTo("2026-12-10");
        var fetched = get(client, id);
        assertThat(fetched.get("status").asString()).isEqualTo("SETTLED");
        assertThat(fetched.get("settledOn").asString()).isEqualTo("2026-12-10");
    }

    @Test
    void settlingAgainChangesTheDate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = pending(client);
        client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}");

        var response = client.putJson(settlement(id), "{\"settledOn\":\"2026-12-11\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(get(client, id).get("settledOn").asString()).isEqualTo("2026-12-11");
    }

    @Test
    void undoingReturnsToPendingAndIsIdempotent() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = pending(client);
        client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}");

        var first = client.delete(settlement(id));
        var second = client.delete(settlement(id));

        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(second.statusCode()).isEqualTo(200);
        assertPending(read(first));
        assertPending(read(second));
        assertPending(get(client, id));
    }

    @Test
    void creatingWithASettlementDateStartsSettled() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var response = client.postJson("/api/transactions", body("Já pago", "10", "2026-12-05", category, "2026-12-04"));
        var withNull = client.postJson("/api/transactions", body("Pendente", "10", "2026-12-05", category, null));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(read(response).get("status").asString()).isEqualTo("SETTLED");
        assertThat(read(response).get("settledOn").asString()).isEqualTo("2026-12-04");
        assertThat(withNull.statusCode()).isEqualTo(201);
        assertPending(read(withNull));
    }

    /** Jackson reads an empty date as null, which would silently create a pending transaction. */
    @Test
    void creatingWithAnEmptySettlementDateIsRefused() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        for (var settledOn : new String[] { "", "  " }) {
            var response = client.postJson("/api/transactions", body("Vazia", "10", "2026-12-05", category, settledOn));
            assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
            assertThat(read(response).get("errors").get("settledOn").asString()).isEqualTo("Informe uma data válida.");
        }
        var unreadable = client.postJson("/api/transactions", body("Texto", "10", "2026-12-05", category, "amanhã"));

        assertThat(unreadable.statusCode()).isEqualTo(400);
        assertThat(read(unreadable).get("detail").asString()).isEqualTo("Não foi possível ler os dados enviados.");
        assertThat(JSON.readTree(client.get("/api/transactions?month=2026-12").body())).isEmpty();
    }

    @Test
    void todayIsAcceptedAndTheFutureIsNot() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = pending(client);

        var todayOnCreate = client.postJson("/api/transactions",
                body("Hoje", "10", "2026-12-05", category, today().toString()));
        var todayOnSettle = client.putJson(settlement(id), "{\"settledOn\":\"" + today() + "\"}");
        var futureOnCreate = client.postJson("/api/transactions",
                body("Futuro", "10", "2026-12-05", category, today().plusDays(2).toString()));
        var futureOnSettle = client.putJson(settlement(id), "{\"settledOn\":\"" + today().plusDays(2) + "\"}");

        assertThat(todayOnCreate.statusCode()).isEqualTo(201);
        assertThat(todayOnSettle.statusCode()).isEqualTo(200);
        assertFutureError(futureOnCreate);
        assertFutureError(futureOnSettle);
        assertThat(get(client, id).get("settledOn").asString()).isEqualTo(today().toString());
    }

    @Test
    void updatingASettledTransactionKeepsItsSettlement() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = pending(client);
        client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}");

        var response = client.putJson("/api/transactions/" + id,
                "{\"description\":\"Editado\",\"amount\":\"99.9\",\"dueOn\":\"2026-12-20\",\"categoryId\":\""
                        + category + "\",\"settledOn\":null,\"status\":\"PENDING\",\"version\":0}");

        assertThat(response.statusCode()).isEqualTo(200);
        var updated = get(client, id);
        assertThat(updated.get("description").asString()).isEqualTo("Editado");
        assertThat(updated.get("status").asString()).isEqualTo("SETTLED");
        assertThat(updated.get("settledOn").asString()).isEqualTo("2026-12-10");
    }

    @Test
    void validatesTheSettlementDate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = pending(client);

        for (var json : new String[] { "{}", "{\"settledOn\":null}", "{\"settledOn\":\"0202-12-05\"}",
                "{\"settledOn\":\"2101-01-01\"}" }) {
            var response = client.putJson(settlement(id), json);
            assertThat(response.statusCode()).as(json + response.body()).isEqualTo(400);
            assertThat(read(response).get("errors").get("settledOn").asString()).isEqualTo("Informe uma data válida.");
        }
        assertThat(client.putJson(settlement(id), "{\"settledOn\":\"amanhã\"}").statusCode()).isEqualTo(400);
        assertPending(get(client, id));
    }

    @Test
    void unknownTransactionAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var path = settlement(UUID.randomUUID().toString());

        var settle = client.putJson(path, "{\"settledOn\":\"2026-12-10\"}");
        var undo = client.delete(path);

        assertThat(settle.statusCode()).isEqualTo(404);
        assertThat(undo.statusCode()).isEqualTo(404);
        assertThat(read(settle).get("detail").asString()).isEqualTo("Lançamento não encontrado.");
    }

    private static String pending(ApiClient client) throws Exception {
        return create(client, "Conta", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();
    }

    private static String settlement(String id) {
        return "/api/transactions/" + id + "/settlement";
    }

    private static void assertPending(tools.jackson.databind.JsonNode transaction) {
        assertThat(transaction.get("status").asString()).isEqualTo("PENDING");
        assertThat(transaction.get("settledOn").isNull()).isTrue();
    }

    private static void assertFutureError(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).get("errors").get("settledOn").asString()).isEqualTo(FUTURE_MESSAGE);
    }
}
