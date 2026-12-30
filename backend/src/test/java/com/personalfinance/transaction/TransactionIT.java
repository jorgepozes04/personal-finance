package com.personalfinance.transaction;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.transaction.TransactionTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.get;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TransactionIT {

    private static final String UNREADABLE = "Não foi possível ler os dados enviados.";
    private static final String AMOUNT_MESSAGE = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    private static final String DATE_MESSAGE = "Informe uma data válida.";
    private static final String CATEGORY_MESSAGE = "Escolha uma categoria.";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createReturnsTheTransactionWithAmountAsString() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var response = client.postJson("/api/transactions", body("Aluguel", "\"1234.56\"", "2026-12-05", category));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"amount\":\"1234.56\"");
        var json = read(response);
        assertThat(json.get("description").asString()).isEqualTo("Aluguel");
        assertThat(json.get("dueOn").asString()).isEqualTo("2026-12-05");
        assertThat(json.get("settledOn").isNull()).isTrue();
        assertThat(json.get("status").asString()).isEqualTo("PENDING");
        assertThat(json.get("category").get("id").asString()).isEqualTo(category);
        assertThat(json.get("category").get("name").asString()).isEqualTo("Moradia");
        assertThat(json.get("category").get("type").asString()).isEqualTo("EXPENSE");
        var fetched = client.get("/api/transactions/" + json.get("id").asString());
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(fetched.body()).contains("\"amount\":\"1234.56\"");
    }

    @Test
    void amountsAlwaysHaveTwoDecimals() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        for (var amount : List.of("\"10\"", "\"1e2\"", "10", "\"10.5\"", "\"0.01\"", "\"9999999999.99\"")) {
            var response = client.postJson("/api/transactions", body("Valor", amount, "2026-12-05", category));
            assertThat(response.statusCode()).as(amount + " " + response.body()).isEqualTo(201);
        }

        var month = JSON.readTree(client.get("/api/transactions?month=2026-12").body());
        var amounts = new ArrayList<String>();
        month.forEach(t -> amounts.add(t.get("amount").asString()));
        assertThat(amounts).containsExactlyInAnyOrder("10.00", "100.00", "10.00", "10.50", "0.01", "9999999999.99");
    }

    @Test
    void scientificNotationIsNormalizedInTheCreateResponseAndInALaterRead() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var ten = client.postJson("/api/transactions", body("Inteiro", "\"10\"", "2026-12-05", category));
        var created = client.postJson("/api/transactions", body("Notação", "\"1e2\"", "2026-12-05", category));

        assertThat(read(ten).get("amount").asString()).isEqualTo("10.00");
        assertThat(read(created).get("amount").asString()).isEqualTo("100.00");
        assertThat(get(client, read(created).get("id").asString()).get("amount").asString()).isEqualTo("100.00");
    }

    @Test
    void refusesInvalidAmounts() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        for (var amount : List.of("\"0\"", "\"-1\"", "\"1.234\"", "\"10000000000\"", "\"\"", "null",
                "\"1e999999999\"", "\"1e-999999999\"", "\"-1e999999999\"", "0", "-5")) {
            assertError(client.postJson("/api/transactions", body("Valor", amount, "2026-12-05", category)), "amount",
                    AMOUNT_MESSAGE);
        }
        assertError(client.postJson("/api/transactions", "{\"description\":\"Valor\",\"dueOn\":\"2026-12-05\","
                + "\"categoryId\":\"" + category + "\"}"), "amount", AMOUNT_MESSAGE);
        var unreadable = client.postJson("/api/transactions", body("Valor", "\"abc\"", "2026-12-05", category));
        assertThat(unreadable.statusCode()).isEqualTo(400);
        assertThat(read(unreadable).get("detail").asString()).isEqualTo(UNREADABLE);
        assertThat(JSON.readTree(client.get("/api/transactions?month=2026-12").body())).isEmpty();
    }

    @Test
    void refusesDatesOutsideTheSupportedRange() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        for (var dueOn : List.of("0202-12-05", "2101-01-01", "1999-12-31")) {
            assertError(client.postJson("/api/transactions", body("Data", "\"1\"", dueOn, category)), "dueOn",
                    DATE_MESSAGE);
        }
        assertError(client.postJson("/api/transactions", body("Data", "1", "2026-12-05", category, "0202-12-05")),
                "settledOn", DATE_MESSAGE);
        assertError(client.postJson("/api/transactions", "{\"description\":\"Data\",\"amount\":\"1\","
                + "\"categoryId\":\"" + category + "\"}"), "dueOn", DATE_MESSAGE);
        assertThat(client.postJson("/api/transactions", body("Data", "\"1\"", "2000-01-01", category)).statusCode())
                .isEqualTo(201);
        assertThat(client.postJson("/api/transactions", body("Data", "\"1\"", "2100-12-31", category)).statusCode())
                .isEqualTo(201);
        assertThat(client.postJson("/api/transactions", body("Data", "\"1\"", "2026-02-30", category)).statusCode())
                .isEqualTo(400);
    }

    @Test
    void validatesDescriptionAndCategory() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        assertError(client.postJson("/api/transactions", body("", "\"1\"", "2026-12-05", category)), "description",
                "Informe uma descrição.");
        assertError(client.postJson("/api/transactions", body("   ", "\"1\"", "2026-12-05", category)),
                "description", "Informe uma descrição.");
        assertError(client.postJson("/api/transactions", body("a".repeat(121), "\"1\"", "2026-12-05", category)),
                "description", "A descrição deve ter no máximo 120 caracteres.");
        assertError(client.postJson("/api/transactions", body("Ok\u0000", "\"1\"", "2026-12-05", category)),
                "description", "Remova os caracteres inválidos.");
        assertError(client.postJson("/api/transactions", body("O\nk", "\"1\"", "2026-12-05", category)),
                "description", "Remova os caracteres inválidos.");
        assertError(client.postJson("/api/transactions",
                "{\"description\":\"Ok\",\"amount\":\"1\",\"dueOn\":\"2026-12-05\"}"), "categoryId",
                CATEGORY_MESSAGE);
        assertError(client.postJson("/api/transactions",
                body("Ok", "\"1\"", "2026-12-05", UUID.randomUUID().toString())), "categoryId", CATEGORY_MESSAGE);
        var maximum = client.postJson("/api/transactions",
                body(" " + "a".repeat(120) + " ", "\"1\"", "2026-12-05", category));
        assertThat(maximum.statusCode()).isEqualTo(201);
        assertThat(read(maximum).get("description").asString()).isEqualTo("a".repeat(120));
    }

    @Test
    void monthIncludesItsFirstAndLastDayOnly() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        for (var dueOn : List.of("2026-11-30", "2026-12-01", "2026-12-31", "2027-01-01")) {
            create(client, "em " + dueOn, "1", dueOn, category);
        }

        assertThat(descriptions(client, "2026-12")).containsExactly("em 2026-12-01", "em 2026-12-31");
        assertThat(descriptions(client, "2026-11")).containsExactly("em 2026-11-30");
        assertThat(descriptions(client, "2027-01")).containsExactly("em 2027-01-01");
    }

    @Test
    void februaryOfALeapYearIncludesThe29th() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        create(client, "bissexto", "1", "2028-02-29", category);
        create(client, "março", "1", "2028-03-01", category);

        assertThat(descriptions(client, "2028-02")).containsExactly("bissexto");
    }

    @Test
    void refusesMissingOrInvalidMonth() throws Exception {
        var client = ApiClient.loggedIn(port);

        for (var path : List.of("/api/transactions", "/api/transactions?month=", "/api/transactions?month=2026-13",
                "/api/transactions?month=abc", "/api/transactions?month=2026-1", "/api/transactions?month=1999-12",
                "/api/transactions?month=2101-01", "/api/transactions?month=%2B999999-12",
                "/api/transactions?month=-0001-12")) {
            var response = client.get(path);
            assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(400);
            assertThat(read(response).get("detail").asString()).as(path).isEqualTo(UNREADABLE);
        }
        assertThat(client.get("/api/transactions?month=2000-01").statusCode()).isEqualTo(200);
        assertThat(client.get("/api/transactions?month=2100-12").statusCode()).isEqualTo(200);
    }

    @Test
    void ordersByDueDateThenCreation() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        create(client, "primeiro dia 10", "1", "2026-12-10", category);
        create(client, "dia 5", "1", "2026-12-05", category);
        create(client, "segundo dia 10", "1", "2026-12-10", category);
        create(client, "terceiro dia 10", "1", "2026-12-10", category);
        create(client, "dia 1", "1", "2026-12-01", category);

        assertThat(descriptions(client, "2026-12")).containsExactly("dia 1", "dia 5", "primeiro dia 10",
                "segundo dia 10", "terceiro dia 10");
    }

    @Test
    void updateChangesEveryFieldAndFollowsTheNewCategoryType() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = create(client, "Aluguel", "1000", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();
        var salary = categoryId(client, "Salário");

        var response = client.putJson("/api/transactions/" + id,
                edit("Salário de janeiro", "\"5000.5\"", "2027-01-05", salary, 0));

        assertThat(response.statusCode()).isEqualTo(200);
        var updated = get(client, id);
        assertThat(updated.get("description").asString()).isEqualTo("Salário de janeiro");
        assertThat(updated.get("amount").asString()).isEqualTo("5000.50");
        assertThat(updated.get("dueOn").asString()).isEqualTo("2027-01-05");
        assertThat(updated.get("category").get("id").asString()).isEqualTo(salary);
        assertThat(updated.get("category").get("type").asString()).isEqualTo("INCOME");
        assertThat(read(response)).isEqualTo(updated);
        assertThat(descriptions(client, "2026-12")).isEmpty();
        assertThat(descriptions(client, "2027-01")).containsExactly("Salário de janeiro");
        var type = jdbcTemplate.queryForObject("SELECT type FROM transactions WHERE id = ?", String.class,
                UUID.fromString(id));
        assertThat(type).isEqualTo("INCOME");
    }

    @Test
    void updateValidatesLikeCreate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Base", "10", "2026-12-05", category).get("id").asString();
        var path = "/api/transactions/" + id;

        assertError(client.putJson(path, edit("", "\"1\"", "2026-12-05", category, 0)), "description",
                "Informe uma descrição.");
        assertError(client.putJson(path, edit("Ok", "\"0\"", "2026-12-05", category, 0)), "amount", AMOUNT_MESSAGE);
        assertError(client.putJson(path, edit("Ok", "\"1\"", "0202-12-05", category, 0)), "dueOn", DATE_MESSAGE);
        assertError(client.putJson(path, edit("Ok", "\"1\"", "2026-12-05", UUID.randomUUID().toString(), 0)),
                "categoryId", CATEGORY_MESSAGE);
        assertThat(client.putJson(path, "{\"description\":").statusCode()).isEqualTo(400);
        assertThat(get(client, id).get("description").asString()).isEqualTo("Base");
    }

    @Test
    void archivedCategoryIsRefusedOnCreateAndWhenSwitchingToIt() throws Exception {
        var client = ApiClient.loggedIn(port);
        var archived = archivedCategory(client, "Antiga");
        var id = create(client, "Aluguel", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();

        var onCreate = client.postJson("/api/transactions", body("Nova", "\"1\"", "2026-12-05", archived));
        var onSwitch = client.putJson("/api/transactions/" + id,
                edit("Aluguel", "\"10\"", "2026-12-05", archived, 0));

        assertError(onCreate, "categoryId", "Esta categoria está arquivada.");
        assertError(onSwitch, "categoryId", "Esta categoria está arquivada.");
        assertThat(get(client, id).get("category").get("name").asString()).isEqualTo("Moradia");
    }

    @Test
    void transactionKeepsItsCategoryAfterItIsArchived() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = JSON.readTree(client.postJson("/api/categories",
                "{\"name\":\"Temporária\",\"type\":\"EXPENSE\",\"color\":\"#112233\"}").body()).get("id").asString();
        var id = create(client, "Antes", "10", "2026-12-05", category).get("id").asString();
        client.putJson("/api/categories/" + category,
                "{\"name\":\"Temporária\",\"color\":\"#112233\",\"archived\":true,\"version\":0}");

        var response = client.putJson("/api/transactions/" + id, edit("Depois", "\"20\"", "2026-12-06", category, 0));

        assertThat(response.statusCode()).isEqualTo(200);
        var updated = get(client, id);
        assertThat(updated.get("description").asString()).isEqualTo("Depois");
        assertThat(updated.get("category").get("id").asString()).isEqualTo(category);
        assertThat(updated.get("category").get("archived").asBoolean()).isTrue();
    }

    @Test
    void deleteAnswers204ThenNotFound() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = create(client, "Apagar", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();

        var first = client.delete("/api/transactions/" + id);
        var second = client.delete("/api/transactions/" + id);

        assertThat(first.statusCode()).isEqualTo(204);
        assertThat(second.statusCode()).isEqualTo(404);
        assertThat(read(second).get("detail").asString()).isEqualTo("Lançamento não encontrado.");
        assertThat(client.get("/api/transactions/" + id).statusCode()).isEqualTo(404);
        assertThat(descriptions(client, "2026-12")).isEmpty();
    }

    @Test
    void unknownTransactionAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = UUID.randomUUID();
        var category = categoryId(client, "Moradia");

        assertThat(client.get("/api/transactions/" + id).statusCode()).isEqualTo(404);
        var update = client.putJson("/api/transactions/" + id, edit("X", "\"1\"", "2026-12-05", category, 0));
        assertThat(update.statusCode()).isEqualTo(404);
        assertThat(read(update).get("detail").asString()).isEqualTo("Lançamento não encontrado.");
        assertThat(client.delete("/api/transactions/" + id).statusCode()).isEqualTo(404);
        assertThat(client.get("/api/transactions/not-a-uuid").statusCode()).isEqualTo(400);
    }

    @Test
    void usersNeverSeeOrChangeEachOthersTransactions() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaCategory = categoryId(ana, "Moradia");
        var id = create(ana, "Só da Ana", "100", "2026-12-05", anaCategory).get("id").asString();
        var path = "/api/transactions/" + id;
        var biaCategory = categoryId(bia, "Moradia");
        var biaId = create(bia, "Da Bia", "1", "2026-12-05", biaCategory).get("id").asString();

        assertThat(descriptions(bia, "2026-12")).containsExactly("Da Bia");
        assertThat(bia.get(path).statusCode()).isEqualTo(404);
        assertThat(bia.putJson(path, edit("Invadida", "\"1\"", "2026-12-06", biaCategory, 0)).statusCode())
                .isEqualTo(404);
        assertThat(bia.delete(path).statusCode()).isEqualTo(404);
        assertThat(bia.putJson(path + "/settlement", "{\"settledOn\":\"2026-12-05\"}").statusCode()).isEqualTo(404);
        assertThat(bia.delete(path + "/settlement").statusCode()).isEqualTo(404);
        assertError(bia.postJson("/api/transactions", body("Roubada", "\"1\"", "2026-12-05", anaCategory)),
                "categoryId", CATEGORY_MESSAGE);
        assertError(bia.putJson("/api/transactions/" + biaId, edit("Da Bia", "\"1\"", "2026-12-05", anaCategory, 0)),
                "categoryId", CATEGORY_MESSAGE);

        var unchanged = get(ana, id);
        assertThat(unchanged.get("description").asString()).isEqualTo("Só da Ana");
        assertThat(unchanged.get("amount").asString()).isEqualTo("100.00");
        assertThat(unchanged.get("dueOn").asString()).isEqualTo("2026-12-05");
        assertThat(unchanged.get("status").asString()).isEqualTo("PENDING");
        assertThat(descriptions(ana, "2026-12")).containsExactly("Só da Ana");
        assertThat(get(bia, biaId).get("category").get("id").asString()).isEqualTo(biaCategory);
    }

    @Test
    void databaseRejectsAnotherUsersCategoryAndTheWrongType() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaId = userId(ana);
        var biaId = userId(bia);
        var anaExpense = UUID.fromString(categoryId(ana, "Moradia"));

        insert(anaId, anaExpense, "EXPENSE", "10.00", "PENDING", null);
        assertThat(count(anaId)).isEqualTo(1);

        assertThatThrownBy(() -> insert(biaId, anaExpense, "EXPENSE", "10.00", "PENDING", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(anaId, anaExpense, "INCOME", "10.00", "PENDING", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(anaId, anaExpense, "EXPENSE", "0.00", "PENDING", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(anaId, anaExpense, "EXPENSE", "10.00", "SETTLED", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(anaId, anaExpense, "EXPENSE", "10.00", "PENDING", LocalDate.of(2026, 12, 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insert(anaId, anaExpense, "EXPENSE", "10.00", "UNKNOWN", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count(anaId)).isEqualTo(1);
        assertThat(count(biaId)).isZero();
    }

    @Test
    void requiresSession() {
        var anonymous = new ApiClient(port);
        var id = UUID.randomUUID();

        assertThat(anonymous.get("/api/transactions?month=2026-12").statusCode()).isEqualTo(401);
        assertThat(anonymous.get("/api/transactions/" + id).statusCode()).isEqualTo(401);
        assertThat(anonymous.postJson("/api/transactions", "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson("/api/transactions/" + id, "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.delete("/api/transactions/" + id).statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson("/api/transactions/" + id + "/settlement", "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.delete("/api/transactions/" + id + "/settlement").statusCode()).isEqualTo(401);
    }

    private void insert(UUID userId, UUID categoryId, String type, String amount, String status, LocalDate settledOn) {
        jdbcTemplate.update("INSERT INTO transactions (user_id, category_id, type, description, amount, due_on, "
                + "settled_on, status) VALUES (?, ?, ?, 'SQL', ?::numeric, DATE '2026-12-05', ?, ?)", userId,
                categoryId, type, amount, settledOn == null ? null : Date.valueOf(settledOn), status);
    }

    private int count(UUID userId) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class,
                userId);
    }

    private static UUID userId(ApiClient client) throws Exception {
        return UUID.fromString(JSON.readTree(client.get("/api/auth/me").body()).get("id").asString());
    }

    private static String archivedCategory(ApiClient client, String name) throws Exception {
        var id = JSON.readTree(client.postJson("/api/categories",
                "{\"name\":\"" + name + "\",\"type\":\"EXPENSE\",\"color\":\"#112233\"}").body()).get("id").asString();
        var archived = client.putJson("/api/categories/" + id,
                "{\"name\":\"" + name + "\",\"color\":\"#112233\",\"archived\":true,\"version\":0}");
        assertThat(archived.statusCode()).isEqualTo(200);
        return id;
    }

    private static List<String> descriptions(ApiClient client, String month) throws Exception {
        var response = client.get("/api/transactions?month=" + month);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var descriptions = new ArrayList<String>();
        for (JsonNode transaction : JSON.readTree(response.body())) {
            descriptions.add(transaction.get("description").asString());
        }
        return descriptions;
    }

    private static void assertError(HttpResponse<String> response, String field, String message) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var errors = JSON.readTree(response.body()).get("errors");
        assertThat(errors).as(response.body()).isNotNull();
        assertThat(errors.get(field)).as(response.body()).isNotNull();
        assertThat(errors.get(field).asString()).isEqualTo(message);
    }
}
