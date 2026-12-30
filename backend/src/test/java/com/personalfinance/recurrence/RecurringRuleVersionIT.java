package com.personalfinance.recurrence;

import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.recurrence.RecurrenceTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.transaction.TransactionTestSupport;

/** The rule is of day 5 and starts on 1 December 2026, today. Its occurrences from January on are pending. */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RecurringRuleVersionIT {

    private static final String STALE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";
    private static final String MISSING = "Recarregue a página e tente de novo.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    private ApiClient client;
    private String housing;
    private UUID ruleId;
    private String path;

    @BeforeEach
    void createRule() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
        client = ApiClient.loggedIn(port);
        housing = categoryId(client, "Moradia");
        ruleId = RecurrenceTestSupport.create(client, "Aluguel", 5, housing, "2026-12-01", null);
        path = RULES + "/" + ruleId;
    }

    @Test
    void editWithTheCurrentVersionSavesAndIncrementsIt() throws Exception {
        assertThat(rule().get("version").asLong()).isZero();

        var response = client.putJson(path, edit("Aluguel", "20", 5, housing, "2026-12-01", null, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isEqualTo(1);
        assertThat(rule().get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithAnOldVersionAnswersStaleVersion() throws Exception {
        var first = client.putJson(path, edit("Aluguel", "20", 5, housing, "2026-12-01", null, 0));

        var second = client.putJson(path, edit("Aluguel", "30", 5, housing, "2026-12-01", null, 0));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(second).get("detail").asString()).isEqualTo(STALE);
        assertThat(rule()).isEqualTo(read(first));
    }

    @Test
    void editWithoutVersionAnswers400() throws Exception {
        var before = rule();

        var response = client.putJson(path, body("Aluguel", "20", 5, housing, "2026-12-01", null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(read(response).get("errors").get("version").asString()).isEqualTo(MISSING);
        assertThat(rule()).isEqualTo(before);
        assertThat(occurrence("2027-01").get("amount").asString()).isEqualTo("10.00");
    }

    @Test
    void editingTheRuleChangesTheVersionOfTheOccurrencesItUpdates() throws Exception {
        var january = occurrence("2027-01");
        assertThat(january.get("version").asLong()).isZero();
        var id = january.get("id").asString();

        var edited = client.putJson(path, edit("Aluguel", "20", 5, housing, "2026-12-01", null, 0));

        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        var updated = TransactionTestSupport.get(client, id);
        assertThat(updated.get("amount").asString()).isEqualTo("20.00");
        assertThat(updated.get("version").asLong()).isEqualTo(1);
        var stale = client.putJson("/api/transactions/" + id,
                TransactionTestSupport.edit("Aluguel", "\"25\"", "2027-01-05", housing, 0));
        assertThat(stale.statusCode()).as(stale.body()).isEqualTo(409);
        assertThat(read(stale).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(TransactionTestSupport.get(client, id)).isEqualTo(updated);
    }

    @Test
    void editingTheRuleWithAnOldVersionLeavesTheOccurrencesAlone() throws Exception {
        var first = client.putJson(path, edit("Aluguel", "20", 5, housing, "2026-12-01", null, 0));
        var january = occurrence("2027-01");

        var second = client.putJson(path, edit("Aluguel novo", "30", 12, housing, "2026-12-01", null, 0));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(rule()).isEqualTo(read(first));
        assertThat(rule().get("amount").asString()).isEqualTo("20.00");
        assertThat(occurrence("2027-01")).isEqualTo(january);
        assertThat(january.get("amount").asString()).isEqualTo("20.00");
        assertThat(january.get("dueOn").asString()).isEqualTo("2027-01-05");
    }

    @Test
    void anOldVersionIsRefusedBeforeTheOtherChecks() throws Exception {
        var leisure = categoryId(client, "Lazer");
        assertThat(client.putJson("/api/categories/" + leisure,
                "{\"name\":\"Lazer\",\"color\":\"#112233\",\"archived\":true,\"version\":0}").statusCode())
                .isEqualTo(200);
        client.putJson(path, edit("Aluguel", "20", 5, housing, "2026-12-01", null, 0));

        var response = client.putJson(path, edit("Aluguel", "20", 5, leisure, "2026-12-01", null, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
        assertThat(read(response).get("code").asString()).isEqualTo("STALE_VERSION");
    }

    @Test
    void savingTheSameValuesKeepsTheVersionOfTheRuleAndOfItsOccurrences() throws Exception {
        var response = client.putJson(path, edit("Aluguel", "10.0", 5, housing, "2026-12-01", null, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isZero();
        assertThat(occurrence("2027-01").get("version").asLong()).isZero();
    }

    private JsonNode rule() throws Exception {
        return read(client.get(path));
    }

    /** The rule's occurrence in the month. */
    private JsonNode occurrence(String month) throws Exception {
        for (var transaction : read(client.get("/api/transactions?month=" + month))) {
            var rule = transaction.get("ruleId");
            if (!rule.isNull() && rule.asString().equals(ruleId.toString())) {
                return transaction;
            }
        }
        throw new AssertionError("No occurrence in " + month);
    }
}
