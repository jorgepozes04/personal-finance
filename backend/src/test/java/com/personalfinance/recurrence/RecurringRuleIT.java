package com.personalfinance.recurrence;

import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.recurrence.RecurrenceTestSupport.create;
import static com.personalfinance.recurrence.RecurrenceTestSupport.dueDates;
import static com.personalfinance.recurrence.RecurrenceTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.node.ObjectNode;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RecurringRuleIT {

    private static final String AMOUNT_MESSAGE = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    private static final String DATE_MESSAGE = "Informe uma data válida.";
    private static final String DAY_MESSAGE = "Informe um dia de 1 a 31.";
    private static final String NOT_FOUND_MESSAGE = "Lançamento fixo não encontrado.";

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
    void createReturnsTheRule() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var response = client.postJson(RULES, body(" Aluguel ", "1234.5", 5, category, "2026-12-21", "2027-12-31"));
        var endless = client.postJson(RULES, "{\"description\":\"Luz\",\"amount\":\"80\",\"dayOfMonth\":10,"
                + "\"categoryId\":\"" + category + "\",\"startsOn\":\"2026-12-01\"}");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(response.body()).contains("\"amount\":\"1234.50\"");
        var rule = read(response);
        assertThat(rule.get("description").asString()).isEqualTo("Aluguel");
        assertThat(rule.get("dayOfMonth").asInt()).isEqualTo(5);
        assertThat(rule.get("startsOn").asString()).isEqualTo("2026-12-21");
        assertThat(rule.get("endsOn").asString()).isEqualTo("2027-12-31");
        assertThat(rule.get("category").get("id").asString()).isEqualTo(category);
        assertThat(endless.statusCode()).as(endless.body()).isEqualTo(201);
        assertThat(read(endless).get("endsOn").isNull()).isTrue();
        var fetched = client.get(RULES + "/" + rule.get("id").asString());
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(read(fetched)).isEqualTo(rule);
    }

    @Test
    void day31CreatesTwelvePendingTransactionsWithTheValuesOfTheRule() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var response = client.postJson(RULES, body("Aluguel", "1234.56", 31, category, "2026-12-01", null));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var ruleId = read(response).get("id").asString();
        var dueDates = new ArrayList<String>();
        for (var month = YearMonth.of(2026, 11); !month.isAfter(YearMonth.of(2027, 12)); month = month.plusMonths(1)) {
            for (var occurrence : read(client.get("/api/transactions?month=" + month))) {
                dueDates.add(occurrence.get("dueOn").asString());
                assertThat(occurrence.get("ruleId").asString()).isEqualTo(ruleId);
                assertThat(occurrence.get("description").asString()).isEqualTo("Aluguel");
                assertThat(occurrence.get("amount").asString()).isEqualTo("1234.56");
                assertThat(occurrence.get("category").get("id").asString()).isEqualTo(category);
                assertThat(occurrence.get("status").asString()).isEqualTo("PENDING");
                assertThat(occurrence.get("settledOn").isNull()).isTrue();
            }
        }
        assertThat(dueDates).containsExactly("2026-12-31", "2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30",
                "2027-05-31", "2027-06-30", "2027-07-31", "2027-08-31", "2027-09-30", "2027-10-31", "2027-11-30");
        assertThat(dueDates(jdbcTemplate, UUID.fromString(ruleId))).isEqualTo(dueDates);
    }

    @Test
    void aDueDateBeforeTheStartIsNotCreated() throws Exception {
        var client = ApiClient.loggedIn(port);

        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-12-21", null);

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(11).startsWith("2027-01-05").endsWith("2027-11-05");
    }

    @Test
    void pastMonthsAreNotCreated() throws Exception {
        var client = ApiClient.loggedIn(port);

        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-01-01", null);

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(12).startsWith("2026-12-05").endsWith("2027-11-05");
    }

    @Test
    void theEndLimitsTheOccurrences() throws Exception {
        var client = ApiClient.loggedIn(port);

        var ruleId = create(client, "Curso", 5, categoryId(client, "Educação"), "2026-12-21", "2027-02-05");

        assertThat(dueDates(jdbcTemplate, ruleId)).containsExactly("2027-01-05", "2027-02-05");
    }

    @Test
    void aRuleThatStartsAfterTheNextTwelveMonthsHasNoOccurrenceYet() throws Exception {
        var client = ApiClient.loggedIn(port);

        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2028-06-01", null);

        assertThat(dueDates(jdbcTemplate, ruleId)).isEmpty();
    }

    /** It is already January in UTC. */
    @Test
    void lateOnTheLastEveningOfTheYearTheCurrentMonthIsStillDecember() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 31, 22, 0));
        var client = ApiClient.loggedIn(port);

        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-01-01", null);

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(12).startsWith("2026-12-05");
    }

    @Test
    void invalidFieldsAnswer400AndCreateNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        assertRefused(client, category, "description", "\"  \"", "Informe uma descrição.");
        assertRefused(client, category, "description", "\"" + "a".repeat(121) + "\"",
                "A descrição deve ter no máximo 120 caracteres.");
        assertRefused(client, category, "description", "\"O\\nk\"", "Remova os caracteres inválidos.");
        for (var amount : new String[] { "null", "\"0\"", "\"1.234\"", "\"10000000000\"" }) {
            assertRefused(client, category, "amount", amount, AMOUNT_MESSAGE);
        }
        for (var day : new String[] { "null", "0", "32", "-1" }) {
            assertRefused(client, category, "dayOfMonth", day, DAY_MESSAGE);
        }
        assertRefused(client, category, "categoryId", "null", "Escolha uma categoria.");
        assertRefused(client, category, "categoryId", "\"" + UUID.randomUUID() + "\"", "Escolha uma categoria.");
        for (var date : new String[] { "null", "\"\"", "\"1999-12-31\"", "\"2101-01-01\"" }) {
            assertRefused(client, category, "startsOn", date, DATE_MESSAGE);
        }
        for (var date : new String[] { "\"\"", "\"  \"", "\"1999-12-31\"", "\"2101-01-01\"" }) {
            assertRefused(client, category, "endsOn", date, DATE_MESSAGE);
        }
        assertRefused(client, category, "endsOn", "\"2026-12-20\"", "O fim não pode ser antes do início.");
        assertRefused(client, category, "endsOn", "\"2027-01-04\"", "Nenhum vencimento cai entre o início e o fim.");

        assertNothingCreated(client);
    }

    @Test
    void anArchivedCategoryIsRefused() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        client.putJson("/api/categories/" + category,
                "{\"name\":\"Moradia\",\"color\":\"#112233\",\"archived\":true,\"version\":0}");

        var response = client.postJson(RULES, body("Aluguel", "10", 5, category, "2026-12-21", null));

        assertError(response, "categoryId", "Esta categoria está arquivada.");
        assertNothingCreated(client);
    }

    @Test
    void listsByDayThenDescriptionIncludingEndedRules() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        create(client, "Seguro", 20, category, "2026-01-01", null);
        create(client, "Luz", 5, category, "2026-01-01", null);
        create(client, "Internet", 10, category, "2026-01-01", "2026-06-30");
        create(client, "Água", 5, category, "2026-01-01", null);
        create(client, "condomínio", 5, category, "2026-01-01", null);

        var response = client.get(RULES);

        assertThat(response.statusCode()).isEqualTo(200);
        var descriptions = new ArrayList<String>();
        read(response).forEach(rule -> descriptions.add(rule.get("description").asString()));
        assertThat(descriptions).containsExactly("Água", "condomínio", "Luz", "Internet", "Seguro");
    }

    @Test
    void anUnknownRuleAnswers404() throws Exception {
        var response = ApiClient.loggedIn(port).get(RULES + "/" + UUID.randomUUID());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(read(response).get("detail").asString()).isEqualTo(NOT_FOUND_MESSAGE);
    }

    @Test
    void requiresSession() {
        var anonymous = new ApiClient(port);

        assertThat(anonymous.get(RULES).statusCode()).isEqualTo(401);
        assertThat(anonymous.get(RULES + "/" + UUID.randomUUID()).statusCode()).isEqualTo(401);
        assertThat(anonymous.postJson(RULES, "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson(RULES + "/" + UUID.randomUUID(), "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.delete(RULES + "/" + UUID.randomUUID()).statusCode()).isEqualTo(401);
    }

    @Test
    void usersNeverSeeOrUseEachOthersData() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaCategory = categoryId(ana, "Moradia");
        var ruleId = create(ana, "Só da Ana", 5, anaCategory, "2026-12-21", null);

        var get = bia.get(RULES + "/" + ruleId);
        var create = bia.postJson(RULES, body("Da Bia", "10", 5, anaCategory, "2026-12-21", null));

        assertThat(read(bia.get(RULES))).isEmpty();
        assertThat(get.statusCode()).isEqualTo(404);
        assertThat(read(get).get("detail").asString()).isEqualTo(NOT_FOUND_MESSAGE);
        assertError(create, "categoryId", "Escolha uma categoria.");
        assertNothingCreated(bia);
        assertThat(read(ana.get(RULES))).hasSize(1);
    }

    @Test
    void theDatabaseRejectsAnotherUsersRuleAndASecondOccurrenceInTheMonth() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaId = userId(ana);
        var biaId = userId(bia);
        var anaCategory = UUID.fromString(categoryId(ana, "Moradia"));
        var biaCategory = UUID.fromString(categoryId(bia, "Moradia"));
        var ruleId = create(ana, "Aluguel", 5, anaCategory.toString(), "2026-12-21", null);
        var january = LocalDate.of(2030, 1, 1);
        var february = LocalDate.of(2030, 2, 1);

        insertOccurrence(anaId, anaCategory, ruleId, january);

        assertThatThrownBy(() -> insertOccurrence(anaId, anaCategory, ruleId, january))
                .isInstanceOf(DuplicateKeyException.class).hasMessageContaining("transactions_rule_month_key");
        assertThatThrownBy(() -> insertOccurrence(biaId, biaCategory, ruleId, february))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("rule_id");
        assertThatThrownBy(() -> insertOccurrence(anaId, anaCategory, ruleId, february.plusDays(1)))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("reference_month");
        assertThatThrownBy(() -> insertOccurrence(anaId, anaCategory, ruleId, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertOccurrence(UUID userId, UUID categoryId, UUID ruleId, LocalDate referenceMonth) {
        jdbcTemplate.update("INSERT INTO transactions (user_id, category_id, type, description, amount, due_on, status, "
                + "rule_id, reference_month) VALUES (?, ?, 'EXPENSE', 'SQL', 10, DATE '2030-01-05', 'PENDING', ?, ?)",
                userId, categoryId, ruleId, referenceMonth);
    }

    /** Sends a valid rule (day 5, from 2026-12-21) with one field replaced by {@code value}, which is raw JSON. */
    private static void assertRefused(ApiClient client, String category, String field, String value, String message)
            throws Exception {
        var rule = (ObjectNode) JSON.readTree(body("Aluguel", "10", 5, category, "2026-12-21", null));
        rule.set(field, JSON.readTree(value));
        assertError(client.postJson(RULES, rule.toString()), field, message);
    }

    private static void assertError(HttpResponse<String> response, String field, String message) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var errors = read(response).get("errors");
        assertThat(errors).as(response.body()).isNotNull();
        assertThat(errors.size()).as(response.body()).isEqualTo(1);
        assertThat(errors.get(field)).as(response.body()).isNotNull();
        assertThat(errors.get(field).asString()).isEqualTo(message);
    }

    private void assertNothingCreated(ApiClient client) throws Exception {
        for (var table : new String[] { "recurring_rules", "transactions" }) {
            assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class,
                    userId(client))).as(table).isZero();
        }
    }
}
