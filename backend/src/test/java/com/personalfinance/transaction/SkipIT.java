package com.personalfinance.transaction;

import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.get;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SkipIT {

    private static final String NOT_A_RULE = "Só é possível pular lançamentos fixos.";
    private static final String SETTLED = "Desfaça o pagamento ou recebimento antes de pular.";
    private static final String SKIPPED = "Reative o lançamento antes de quitá-lo.";
    private static final String FROM_RULE = "Este lançamento vem de um fixo. Pule-o em vez de excluir.";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void skippingAndReactivatingAreIdempotent() throws Exception {
        var client = ApiClient.loggedIn(port);
        withRule(client);
        var id = occurrence(client, "2027-01");

        for (var i = 0; i < 2; i++) {
            var skipped = client.putJson(skip(id), "");
            assertThat(skipped.statusCode()).isEqualTo(200);
            assertThat(read(skipped).get("status").asString()).isEqualTo("SKIPPED");
            assertThat(read(skipped).get("settledOn").isNull()).isTrue();
        }
        assertThat(get(client, id).get("status").asString()).isEqualTo("SKIPPED");

        for (var i = 0; i < 2; i++) {
            var reactivated = client.delete(skip(id));
            assertThat(reactivated.statusCode()).isEqualTo(200);
            assertThat(read(reactivated).get("status").asString()).isEqualTo("PENDING");
        }
        assertThat(get(client, id).get("status").asString()).isEqualTo("PENDING");
    }

    @Test
    void skippingAnOrdinaryTransactionIsRefused() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = TransactionTestSupport.create(client, "Mercado", "10", "2026-12-05", categoryId(client, "Moradia"))
                .get("id").asString();

        assertConflict(client.putJson(skip(id), ""), NOT_A_RULE);
        assertThat(get(client, id).get("status").asString()).isEqualTo("PENDING");
    }

    @Test
    void skippingASettledOccurrenceIsRefusedAndReactivatingItChangesNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        withRule(client);
        var id = occurrence(client, "2026-12");
        client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}");

        assertConflict(client.putJson(skip(id), ""), SETTLED);
        var reactivated = client.delete(skip(id));

        assertThat(reactivated.statusCode()).isEqualTo(200);
        var fetched = get(client, id);
        assertThat(fetched.get("status").asString()).isEqualTo("SETTLED");
        assertThat(fetched.get("settledOn").asString()).isEqualTo("2026-12-10");
    }

    @Test
    void settlingASkippedOccurrenceIsRefusedAndUndoingTheSettlementKeepsItSkipped() throws Exception {
        var client = ApiClient.loggedIn(port);
        withRule(client);
        var id = occurrence(client, "2027-01");
        client.putJson(skip(id), "");

        assertConflict(client.putJson(settlement(id), "{\"settledOn\":\"2026-12-10\"}"), SKIPPED);
        var undone = client.delete(settlement(id));

        assertThat(undone.statusCode()).isEqualTo(200);
        assertThat(read(undone).get("status").asString()).isEqualTo("SKIPPED");
        assertThat(get(client, id).get("status").asString()).isEqualTo("SKIPPED");
    }

    @Test
    void anOccurrenceCannotBeDeletedWhateverItsStatus() throws Exception {
        var client = ApiClient.loggedIn(port);
        withRule(client);
        var pending = occurrence(client, "2027-01");
        var skipped = occurrence(client, "2027-02");
        var settled = occurrence(client, "2027-03");
        client.putJson(skip(skipped), "");
        client.putJson(settlement(settled), "{\"settledOn\":\"2026-12-10\"}");

        for (var id : new String[] { pending, skipped, settled }) {
            assertConflict(client.delete("/api/transactions/" + id), FROM_RULE);
            assertThat(client.get("/api/transactions/" + id).statusCode()).isEqualTo(200);
        }
    }

    @Test
    void editingOneOccurrenceChangesNeitherTheRuleNorTheOtherMonths() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var ruleId = create(client, "Aluguel", 5, category, "2026-12-01", null);
        var january = occurrence(client, "2027-01");
        var february = occurrence(client, "2027-02");

        var response = client.putJson("/api/transactions/" + january,
                edit("Aluguel extra", "\"99.90\"", "2027-01-08", category, 0));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(read(response).get("ruleId").asString()).isEqualTo(ruleId.toString());
        var rule = JSON.readTree(client.get(RULES + "/" + ruleId).body());
        assertThat(rule.get("description").asString()).isEqualTo("Aluguel");
        assertThat(rule.get("amount").asString()).isEqualTo("10.00");
        var other = get(client, february);
        assertThat(other.get("description").asString()).isEqualTo("Aluguel");
        assertThat(other.get("amount").asString()).isEqualTo("10.00");
        assertThat(other.get("dueOn").asString()).isEqualTo("2027-02-05");
        assertThat(adjusted(february)).isFalse();
    }

    @Test
    void anOccurrenceIsAdjustedOnlyWhenAValueChanges() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var other = categoryId(client, "Lazer");
        create(client, "Aluguel", 5, category, "2026-12-01", null);

        var unchanged = occurrence(client, "2027-01");
        // "10" equals the stored 10.00 by compareTo
        assertThat(client.putJson("/api/transactions/" + unchanged,
                edit("Aluguel", "\"10\"", "2027-01-05", category, 0)).statusCode()).isEqualTo(200);
        assertThat(adjusted(unchanged)).isFalse();

        var variants = new String[][] {
                { "2027-02", "Aluguel novo", "10", "2027-02-05", category },
                { "2027-03", "Aluguel", "10.01", "2027-03-05", category },
                { "2027-04", "Aluguel", "10", "2027-04-06", category },
                { "2027-05", "Aluguel", "10", "2027-05-05", other } };
        for (var v : variants) {
            var id = occurrence(client, v[0]);
            var response = client.putJson("/api/transactions/" + id, edit(v[1], "\"" + v[2] + "\"", v[3], v[4], 0));
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(adjusted(id)).as(v[0]).isTrue();
        }
    }

    @Test
    void movingTheDueDateToAnotherMonthKeepsTheReferenceMonth() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        create(client, "Aluguel", 5, category, "2026-12-01", null);
        var april = occurrence(client, "2027-04");

        client.putJson("/api/transactions/" + april, edit("Aluguel", "\"10\"", "2027-05-02", category, 0));

        assertThat(jdbcTemplate.queryForObject("SELECT reference_month::text FROM transactions WHERE id = ?",
                String.class, UUID.fromString(april))).isEqualTo("2027-04-01");
    }

    @Test
    void anOrdinaryTransactionIsNeverMarkedAsAdjusted() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = TransactionTestSupport.create(client, "Mercado", "10", "2026-12-05", category).get("id").asString();

        client.putJson("/api/transactions/" + id, edit("Feira", "\"20\"", "2026-12-06", category, 0));

        assertThat(adjusted(id)).isFalse();
    }

    @Test
    void anotherUserGetsNotFoundAndTheOccurrenceStaysTheSame() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        create(ana, "Aluguel", 5, categoryId(ana, "Moradia"), "2026-12-01", null);
        var id = occurrence(ana, "2027-01");
        ana.putJson(skip(id), "");

        var skipping = bia.putJson(skip(id), "");
        var reactivating = bia.delete(skip(id));

        for (var response : new HttpResponse<?>[] { skipping, reactivating }) {
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(JSON.readTree((String) response.body()).get("detail").asString())
                    .isEqualTo("Lançamento não encontrado.");
        }
        assertThat(get(ana, id).get("status").asString()).isEqualTo("SKIPPED");
    }

    private static void withRule(ApiClient client) throws Exception {
        create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-12-01", null);
    }

    private static String skip(String id) {
        return "/api/transactions/" + id + "/skip";
    }

    private static String settlement(String id) {
        return "/api/transactions/" + id + "/settlement";
    }

    /** The id of the occurrence the client's only rule has in that month ({@code yyyy-MM}). */
    private static String occurrence(ApiClient client, String month) throws Exception {
        JsonNode list = JSON.readTree(client.get("/api/transactions?month=" + month).body());
        for (var transaction : list) {
            if (!transaction.get("ruleId").isNull()) {
                return transaction.get("id").asString();
            }
        }
        throw new AssertionError("No occurrence in " + month);
    }

    private boolean adjusted(String id) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT adjusted FROM transactions WHERE id = ?",
                Boolean.class, UUID.fromString(id)));
    }

    private static void assertConflict(HttpResponse<String> response, String detail) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
        assertThat(JSON.readTree(response.body()).get("detail").asString()).isEqualTo(detail);
    }
}
