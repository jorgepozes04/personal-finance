package com.personalfinance.recurrence;

import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
import com.personalfinance.transaction.TransactionTestSupport;

/** The rule is of day 10, created in December 2026; every change happens on 15 February 2027. */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RecurringRuleUpdateIT {

    private static final String NOT_FOUND_MESSAGE = "Lançamento fixo não encontrado.";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MutableClock clock;

    private ApiClient client;
    private String housing;
    private UUID ruleId;

    @BeforeEach
    void createRuleInDecemberAndMoveToFebruary() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
        client = ApiClient.loggedIn(port);
        housing = categoryId(client, "Moradia");
        ruleId = RecurrenceTestSupport.create(client, "Aluguel", 10, housing, "2026-12-01", null);
        clock.set(LocalDateTime.of(2027, 2, 15, 12, 0));
    }

    @Test
    void changesThePendingOccurrencesFromTheCurrentMonthOn() throws Exception {
        var before = occurrences();
        var marchId = occurrenceId("2027-03");

        var response = put(" Aluguel novo ", "1234.5", 12, categoryId(client, "Lazer"), "2026-12-01", null);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var rule = read(response);
        assertThat(rule.get("id").asString()).isEqualTo(ruleId.toString());
        assertThat(rule.get("description").asString()).isEqualTo("Aluguel novo");
        assertThat(rule.get("amount").asString()).isEqualTo("1234.50");
        assertThat(rule.get("dayOfMonth").asInt()).isEqualTo(12);
        assertThat(rule.get("category").get("name").asString()).isEqualTo("Lazer");
        assertThat(read(client.get(RULES + "/" + ruleId))).isEqualTo(rule);
        var expected = new TreeMap<String, String>();
        for (var month : List.of("2026-12", "2027-01")) {
            expected.put(month, before.get(month));
        }
        for (var month : List.of("2027-02", "2027-03", "2027-04", "2027-05", "2027-06", "2027-07", "2027-08", "2027-09",
                "2027-10", "2027-11", "2027-12", "2028-01")) {
            expected.put(month, "Aluguel novo|1234.50|" + month + "-12|Lazer|EXPENSE|PENDING|f");
        }
        assertThat(occurrences()).isEqualTo(expected);
        assertThat(before.get("2027-01")).isEqualTo("Aluguel|10.00|2027-01-10|Moradia|EXPENSE|PENDING|f");
        assertThat(occurrenceId("2027-03")).isEqualTo(marchId);
    }

    @Test
    void settledSkippedAndAdjustedOccurrencesKeepTheirValues() throws Exception {
        settle("2027-02");
        skip("2027-03");
        adjust("2027-04");
        var before = occurrences();

        var response = put("Aluguel novo", "20", 12, categoryId(client, "Lazer"), "2026-12-01", null);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(before).containsEntry("2027-02", "Aluguel|10.00|2027-02-10|Moradia|EXPENSE|SETTLED|2027-02-09|f")
                .containsEntry("2027-03", "Aluguel|10.00|2027-03-10|Moradia|EXPENSE|SKIPPED|f")
                .containsEntry("2027-04", "Ajustado|99.00|2027-04-20|Moradia|EXPENSE|PENDING|t");
        assertThat(occurrences()).hasSize(14)
                .containsEntry("2027-02", before.get("2027-02"))
                .containsEntry("2027-03", before.get("2027-03"))
                .containsEntry("2027-04", before.get("2027-04"))
                .containsEntry("2027-05", "Aluguel novo|20.00|2027-05-12|Lazer|EXPENSE|PENDING|f");
    }

    @Test
    void day31BecomesTheLastDayOfShortMonths() throws Exception {
        put("Aluguel", "10", 31, housing, "2026-12-01", null);

        assertThat(occurrences()).hasSize(14)
                .containsEntry("2027-01", "Aluguel|10.00|2027-01-10|Moradia|EXPENSE|PENDING|f")
                .containsEntry("2027-02", "Aluguel|10.00|2027-02-28|Moradia|EXPENSE|PENDING|f")
                .containsEntry("2027-03", "Aluguel|10.00|2027-03-31|Moradia|EXPENSE|PENDING|f");
    }

    @Test
    void anEndRemovesTheOccurrencesAfterItAndRemovingTheEndBringsThemBack() throws Exception {
        adjust("2027-08");
        var adjusted = occurrences().get("2027-08");

        put("Aluguel", "10", 10, housing, "2026-12-01", "2027-06-30");

        assertThat(occurrences()).containsOnlyKeys("2026-12", "2027-01", "2027-02", "2027-03", "2027-04", "2027-05",
                "2027-06", "2027-08").containsEntry("2027-08", adjusted);

        var response = put("Aluguel", "10", 10, housing, "2026-12-01", null);

        assertThat(read(response).get("endsOn").isNull()).isTrue();
        assertThat(occurrences()).containsOnlyKeys("2026-12", "2027-01", "2027-02", "2027-03", "2027-04", "2027-05",
                "2027-06", "2027-07", "2027-08", "2027-09", "2027-10", "2027-11", "2027-12", "2028-01")
                .containsEntry("2027-07", "Aluguel|10.00|2027-07-10|Moradia|EXPENSE|PENDING|f")
                .containsEntry("2027-08", adjusted);
    }

    @Test
    void aLaterStartRemovesTheOccurrencesBeforeItFromTheCurrentMonthOn() throws Exception {
        put("Aluguel", "10", 10, housing, "2027-04-01", null);

        assertThat(occurrences()).containsOnlyKeys("2026-12", "2027-01", "2027-04", "2027-05", "2027-06", "2027-07",
                "2027-08", "2027-09", "2027-10", "2027-11", "2027-12", "2028-01");
    }

    @Test
    void aCategoryOfTheOtherTypeChangesTheTypeOfTheUpdatedOccurrences() throws Exception {
        var response = put("Aluguel", "10", 10, categoryId(client, "Salário"), "2026-12-01", null);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(occurrences()).hasSize(14)
                .containsEntry("2027-01", "Aluguel|10.00|2027-01-10|Moradia|EXPENSE|PENDING|f")
                .containsEntry("2027-02", "Aluguel|10.00|2027-02-10|Salário|INCOME|PENDING|f")
                .containsEntry("2028-01", "Aluguel|10.00|2028-01-10|Salário|INCOME|PENDING|f");
    }

    @Test
    void theRuleMayKeepItsArchivedCategoryButNotSwitchToOne() throws Exception {
        var leisure = categoryId(client, "Lazer");
        archive("Moradia", housing);
        archive("Lazer", leisure);

        var kept = put("Aluguel", "20", 10, housing, "2026-12-01", null);
        var switched = put("Aluguel", "30", 10, leisure, "2026-12-01", null);

        assertThat(kept.statusCode()).as(kept.body()).isEqualTo(200);
        assertRefused(switched, "categoryId", "Esta categoria está arquivada.");
        assertThat(occurrences()).hasSize(14)
                .containsEntry("2027-02", "Aluguel|20.00|2027-02-10|Moradia|EXPENSE|PENDING|f");
    }

    @Test
    void anInvalidRequestChangesNothing() throws Exception {
        var rule = read(client.get(RULES + "/" + ruleId));
        var before = occurrences();

        assertRefused(put("Novo", "0", 12, housing, "2026-12-01", null), "amount",
                "Informe um valor entre 0,01 e 9.999.999.999,99.");
        assertRefused(put("Novo", "20", 12, UUID.randomUUID().toString(), "2026-12-01", null), "categoryId",
                "Escolha uma categoria.");
        assertRefused(put("Novo", "20", 12, housing, "2027-03-01", "2027-02-28"), "endsOn",
                "O fim não pode ser antes do início.");
        assertRefused(put("Novo", "20", 12, housing, "2027-03-13", "2027-04-11"), "endsOn",
                "Nenhum vencimento cai entre o início e o fim.");

        assertThat(read(client.get(RULES + "/" + ruleId))).isEqualTo(rule);
        assertThat(occurrences()).isEqualTo(before);
    }

    @Test
    void deletingRemovesThePendingAndSkippedOccurrencesFromTheCurrentMonthOn() throws Exception {
        settle("2027-03");
        skip("2027-04");
        adjust("2027-05");
        var remaining = List.of(occurrenceId("2026-12"), occurrenceId("2027-01"), occurrenceId("2027-03"));

        var deleted = client.delete(RULES + "/" + ruleId);

        assertThat(deleted.statusCode()).isEqualTo(204);
        assertNotFound(client.get(RULES + "/" + ruleId));
        assertThat(jdbcTemplate.queryForList("SELECT id FROM transactions WHERE user_id = ? ORDER BY due_on", UUID.class,
                RecurrenceTestSupport.userId(client))).isEqualTo(remaining);
        for (var id : remaining) {
            assertThat(TransactionTestSupport.get(client, id.toString()).get("ruleId").isNull()).isTrue();
        }
        assertThat(TransactionTestSupport.get(client, remaining.get(2).toString()).get("status").asString())
                .isEqualTo("SETTLED");
        for (var id : remaining) {
            assertThat(client.delete("/api/transactions/" + id).statusCode()).isEqualTo(204);
        }
        assertNotFound(client.delete(RULES + "/" + ruleId));
    }

    @Test
    void anotherUsersRuleAnswers404AndStaysUnchanged() throws Exception {
        var bia = ApiClient.loggedIn(port);
        var rule = read(client.get(RULES + "/" + ruleId));
        var before = occurrences();

        assertNotFound(bia.putJson(RULES + "/" + ruleId,
                edit("Da Bia", "20", 12, categoryId(bia, "Moradia"), "2026-12-01", null, 0)));
        assertNotFound(bia.delete(RULES + "/" + ruleId));

        assertThat(read(client.get(RULES + "/" + ruleId))).isEqualTo(rule);
        assertThat(occurrences()).hasSize(12).isEqualTo(before);
    }

    @Test
    void aSkippedMonthLeftByADeletedRuleStaysSkippedAndCanBeReactivated() throws Exception {
        skip("2027-01");
        var id = occurrenceId("2027-01").toString();

        assertThat(client.delete(RULES + "/" + ruleId).statusCode()).isEqualTo(204);

        var left = TransactionTestSupport.get(client, id);
        assertThat(left.get("status").asString()).isEqualTo("SKIPPED");
        assertThat(left.get("ruleId").isNull()).isTrue();
        var reactivated = client.delete("/api/transactions/" + id + "/skip");
        assertThat(reactivated.statusCode()).as(reactivated.body()).isEqualTo(200);
        assertThat(read(reactivated)).isEqualTo(TransactionTestSupport.get(client, id));
        assertThat(stored(id)).isEqualTo("Aluguel|10.00|2027-01-10|PENDING|f");
    }

    @Test
    void reactivatingFromTheCurrentMonthOnAppliesTheCurrentRule() throws Exception {
        skip("2027-02");
        skip("2027-04");
        put("Aluguel novo", "1800", 20, categoryId(client, "Salário"), "2026-12-01", null);

        var february = reactivate("2027-02");
        var april = reactivate("2027-04");

        assertThat(february.get("status").asString()).isEqualTo("PENDING");
        assertThat(february.get("dueOn").asString()).isEqualTo("2027-02-20");
        assertThat(april.get("description").asString()).isEqualTo("Aluguel novo");
        assertThat(april.get("amount").asString()).isEqualTo("1800.00");
        assertThat(april.get("dueOn").asString()).isEqualTo("2027-04-20");
        assertThat(april.get("category").get("name").asString()).isEqualTo("Salário");
        assertThat(occurrences()).hasSize(14)
                .containsEntry("2027-02", "Aluguel novo|1800.00|2027-02-20|Salário|INCOME|PENDING|f")
                .containsEntry("2027-04", "Aluguel novo|1800.00|2027-04-20|Salário|INCOME|PENDING|f");

        put("Aluguel", "1900", 20, housing, "2026-12-01", null);

        assertThat(occurrences())
                .containsEntry("2027-04", "Aluguel|1900.00|2027-04-20|Moradia|EXPENSE|PENDING|f");
    }

    @Test
    void aMonthReactivatedOutsideTheRuleKeepsItsValuesAndSurvivesTheNextEdit() throws Exception {
        skip("2027-02");
        skip("2027-08");
        put("Aluguel novo", "20", 12, housing, "2027-03-01", "2027-06-30");

        reactivate("2027-02");
        reactivate("2027-08");

        var february = "Aluguel|10.00|2027-02-10|Moradia|EXPENSE|PENDING|t";
        var august = "Aluguel|10.00|2027-08-10|Moradia|EXPENSE|PENDING|t";
        assertThat(occurrences()).containsEntry("2027-02", february).containsEntry("2027-08", august);

        put("Aluguel novo", "30", 12, housing, "2027-03-01", "2027-06-30");

        assertThat(occurrences()).containsEntry("2027-02", february).containsEntry("2027-08", august)
                .containsEntry("2027-03", "Aluguel novo|30.00|2027-03-12|Moradia|EXPENSE|PENDING|f");
    }

    @Test
    void anAdjustedOrPastMonthIsReactivatedWithItsOwnValues() throws Exception {
        skip("2027-01");
        adjust("2027-04");
        skip("2027-04");
        put("Aluguel novo", "20", 12, housing, "2026-12-01", null);

        reactivate("2027-01");
        reactivate("2027-04");

        assertThat(occurrences()).containsEntry("2027-01", "Aluguel|10.00|2027-01-10|Moradia|EXPENSE|PENDING|f")
                .containsEntry("2027-04", "Ajustado|99.00|2027-04-20|Moradia|EXPENSE|PENDING|t");
    }

    @Test
    void neitherReactivatingAMonthThatIsNotSkippedNorUndoingAPaymentAppliesTheRule() throws Exception {
        settle("2027-02");
        adjust("2027-03");
        put("Aluguel novo", "20", 12, housing, "2026-12-01", null);
        var before = occurrences();

        reactivate("2027-02");
        reactivate("2027-03");
        reactivate("2027-04");

        assertThat(occurrences()).isEqualTo(before);

        assertThat(client.delete("/api/transactions/" + occurrenceId("2027-02") + "/settlement").statusCode())
                .isEqualTo(200);

        assertThat(occurrences()).containsEntry("2027-02", "Aluguel|10.00|2027-02-10|Moradia|EXPENSE|PENDING|f");
    }

    @Test
    void anotherUserCannotReactivateAMonth() throws Exception {
        skip("2027-04");
        put("Aluguel novo", "20", 12, housing, "2026-12-01", null);
        var before = occurrences();

        var response = ApiClient.loggedIn(port).delete("/api/transactions/" + occurrenceId("2027-04") + "/skip");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(404);
        assertThat(read(response).get("detail").asString()).isEqualTo("Lançamento não encontrado.");
        assertThat(occurrences()).isEqualTo(before)
                .containsEntry("2027-04", "Aluguel|10.00|2027-04-10|Moradia|EXPENSE|SKIPPED|f");
    }

    /** Edits from the current version: an earlier edit in the test may have changed it. */
    private HttpResponse<String> put(String description, String amount, int dayOfMonth, String categoryId,
            String startsOn, String endsOn) {
        return client.putJson(RULES + "/" + ruleId, edit(description, amount, dayOfMonth, categoryId, startsOn, endsOn,
                RecurrenceTestSupport.version(client, ruleId)));
    }

    private void settle(String month) {
        assertThat(client.putJson("/api/transactions/" + occurrenceId(month) + "/settlement",
                "{\"settledOn\":\"2027-02-09\"}").statusCode()).isEqualTo(200);
    }

    private void skip(String month) {
        assertThat(client.putJson("/api/transactions/" + occurrenceId(month) + "/skip", "").statusCode()).isEqualTo(200);
    }

    private JsonNode reactivate(String month) throws Exception {
        var response = client.delete("/api/transactions/" + occurrenceId(month) + "/skip");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return read(response);
    }

    /** Edits from the current version: editing the rule may have changed it. */
    private void adjust(String month) {
        var id = occurrenceId(month);
        assertThat(client.putJson("/api/transactions/" + id, TransactionTestSupport.edit("Ajustado", "\"99\"",
                month + "-20", housing, TransactionTestSupport.version(client, id))).statusCode()).isEqualTo(200);
    }

    private void archive(String name, String id) {
        assertThat(client.putJson("/api/categories/" + id,
                "{\"name\":\"" + name + "\",\"color\":\"#112233\",\"archived\":true,\"version\":0}").statusCode())
                .isEqualTo(200);
    }

    private UUID occurrenceId(String month) {
        return jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE rule_id = ? AND reference_month = ?::date",
                UUID.class, ruleId, month + "-01");
    }

    /** Also for a transaction whose rule is gone: description, amount, due date, status and whether it was adjusted. */
    private String stored(String id) {
        return jdbcTemplate.queryForObject("SELECT concat_ws('|', description, amount, due_on, status, adjusted)"
                + " FROM transactions WHERE id = ?::uuid", String.class, id);
    }

    /**
     * By reference month: description, amount, due date, category, type, status, settlement date if any, and whether it
     * was adjusted. The unique constraint guarantees one per month.
     */
    private Map<String, String> occurrences() {
        var result = new TreeMap<String, String>();
        jdbcTemplate.query("SELECT to_char(t.reference_month, 'YYYY-MM'), concat_ws('|', t.description, t.amount, t.due_on,"
                + " c.name, t.type, t.status, t.settled_on, t.adjusted) FROM transactions t"
                + " JOIN categories c ON c.id = t.category_id WHERE t.rule_id = ?",
                row -> {
                    result.put(row.getString(1), row.getString(2));
                }, ruleId);
        return result;
    }

    private static void assertRefused(HttpResponse<String> response, String field, String message) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var errors = read(response).get("errors");
        assertThat(errors.size()).as(response.body()).isEqualTo(1);
        assertThat(errors.get(field)).as(response.body()).isNotNull();
        assertThat(errors.get(field).asString()).isEqualTo(message);
    }

    private static void assertNotFound(HttpResponse<String> response) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(404);
        assertThat(read(response).get("detail").asString()).isEqualTo(NOT_FOUND_MESSAGE);
    }
}
