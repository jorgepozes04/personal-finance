package com.personalfinance.transaction;

import static com.personalfinance.transaction.TransactionTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.get;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.recurrence.RecurrenceTestSupport;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TransactionVersionIT {

    private static final String STALE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";
    private static final String MISSING = "Recarregue a página e tente de novo.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void editWithTheCurrentVersionSavesAndIncrementsIt() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var created = create(client, "Aluguel", "10", "2026-12-05", category);
        assertThat(created.get("version").asLong()).isZero();
        var id = created.get("id").asString();

        var response = client.putJson("/api/transactions/" + id, edit("Aluguel", "\"20\"", "2026-12-05", category, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isEqualTo(1);
        assertThat(get(client, id).get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithAnOldVersionAnswersStaleVersion() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Aluguel", "10", "2026-12-05", category).get("id").asString();

        var first = client.putJson("/api/transactions/" + id, edit("Aluguel", "\"20\"", "2026-12-05", category, 0));
        var second = client.putJson("/api/transactions/" + id, edit("Aluguel", "\"30\"", "2026-12-05", category, 0));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(second).get("detail").asString()).isEqualTo(STALE);
        var saved = get(client, id);
        assertThat(saved.get("amount").asString()).isEqualTo("20.00");
        assertThat(saved.get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithoutVersionAnswers400() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Aluguel", "10", "2026-12-05", category).get("id").asString();

        var response = client.putJson("/api/transactions/" + id, body("Aluguel", "\"20\"", "2026-12-05", category));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(read(response).get("errors").get("version").asString()).isEqualTo(MISSING);
        assertThat(get(client, id).get("amount").asString()).isEqualTo("10.00");
    }

    @Test
    void settlingKeepsTheVersionSoAnOpenFormStillSaves() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Aluguel", "10", "2026-12-05", category).get("id").asString();

        var settled = client.putJson("/api/transactions/" + id + "/settlement", "{\"settledOn\":\"2026-12-10\"}");
        var unsettled = client.delete("/api/transactions/" + id + "/settlement");
        var edited = client.putJson("/api/transactions/" + id, edit("Aluguel", "\"20\"", "2026-12-05", category, 0));

        assertThat(settled.statusCode()).as(settled.body()).isEqualTo(200);
        assertThat(read(settled).get("version").asLong()).isZero();
        assertThat(unsettled.statusCode()).as(unsettled.body()).isEqualTo(200);
        assertThat(read(unsettled).get("version").asLong()).isZero();
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(read(edited).get("amount").asString()).isEqualTo("20.00");
    }

    @Test
    void skippingAndReactivatingKeepTheVersionSoAnOpenFormStillSaves() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        RecurrenceTestSupport.create(client, "Aluguel", 5, category, "2026-12-01", null);
        var id = occurrence(client, "2027-01");

        var skipped = client.putJson("/api/transactions/" + id + "/skip", "");
        var reactivated = client.delete("/api/transactions/" + id + "/skip");
        var edited = client.putJson("/api/transactions/" + id, edit("Aluguel", "\"20\"", "2027-01-05", category, 0));

        assertThat(skipped.statusCode()).as(skipped.body()).isEqualTo(200);
        assertThat(read(skipped).get("version").asLong()).isZero();
        assertThat(reactivated.statusCode()).as(reactivated.body()).isEqualTo(200);
        assertThat(read(reactivated).get("version").asLong()).isZero();
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(read(edited).get("version").asLong()).isEqualTo(1);
    }

    @Test
    void savingTheSameValuesKeepsTheVersion() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Aluguel", "10", "2026-12-05", category).get("id").asString();

        var response = client.putJson("/api/transactions/" + id,
                edit("Aluguel", "\"10.0\"", "2026-12-05", category, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isZero();
    }

    /** The id of the rule's occurrence in the month. */
    private static String occurrence(ApiClient client, String month) throws Exception {
        for (var transaction : read(client.get("/api/transactions?month=" + month))) {
            if (!transaction.get("ruleId").isNull()) {
                return transaction.get("id").asString();
            }
        }
        throw new AssertionError("No occurrence in " + month);
    }
}
