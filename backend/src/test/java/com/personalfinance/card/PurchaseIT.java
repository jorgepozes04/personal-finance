package com.personalfinance.card;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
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
import com.personalfinance.MutableClock;
import com.personalfinance.RowLock;
import com.personalfinance.TestcontainersConfiguration;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.hibernate.orm.jdbc.error=OFF") // expected constraint failures
class PurchaseIT {

    private static final String AMOUNT = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    private static final String DATE = "Informe uma data válida.";
    private static final String FUTURE = "A data não pode estar no futuro.";
    private static final String COUNT = "Informe de 1 a 24 parcelas.";
    private static final String CENT = "Cada parcela precisa ter pelo menos R$ 0,01.";
    private static final String EXPENSE_CATEGORY = "Escolha uma categoria de saída.";
    private static final String CATEGORY = "Escolha uma categoria.";
    private static final String CARD = "Escolha um cartão.";
    private static final String ARCHIVED_CARD = "Este cartão está arquivado.";
    private static final String NOT_FOUND = "Compra não encontrada.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void resetClock() {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void purchaseInThreeInstallmentsCreatesThreeInvoicesAndNoTransaction() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");

        var response = client.postJson("/api/purchases", purchase(card, "Geladeira", "600.00", 3, "2026-12-17", food));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var json = JSON.readTree(response.body());
        assertThat(json.get("cardId").asString()).isEqualTo(card);
        assertThat(json.get("description").asString()).isEqualTo("Geladeira");
        assertThat(json.get("amount").asString()).isEqualTo("600.00");
        assertThat(json.get("installmentCount").asInt()).isEqualTo(3);
        assertThat(json.get("purchasedOn").asString()).isEqualTo("2026-12-17");
        assertThat(json.get("category").get("id").asString()).isEqualTo(food);
        assertThat(json.get("category").get("type").asString()).isEqualTo("EXPENSE");
        assertThat(json.get("locked").asBoolean()).isFalse();
        assertThat(installments(json)).containsExactly("1 200.00 2027-01", "2 200.00 2027-02", "3 200.00 2027-03");
        assertThat(invoices(card)).containsExactly(
                "2027-01-01 closes 2026-12-25 due 2027-01-05 total 200.00",
                "2027-02-01 closes 2027-01-25 due 2027-02-05 total 200.00",
                "2027-03-01 closes 2027-02-25 due 2027-03-05 total 200.00");
        var invoiceIds = new ArrayList<String>();
        json.get("installments").forEach(i -> invoiceIds.add(i.get("invoiceId").asString()));
        assertThat(invoiceIds).containsExactlyElementsOf(invoiceIdsByMonth(card).values());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class,
                userId(client))).isZero();
        var read = client.get("/api/purchases/" + json.get("id").asString());
        assertThat(read.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(read.body())).isEqualTo(json);
    }

    @Test
    void remainingCentsGoToTheFirstInstallmentAndAmountsHaveTwoDecimals() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Inter", 25, 5);
        var food = categoryId(client, "Alimentação");

        var thirds = read(client.postJson("/api/purchases", purchase(card, "Terços", "100", 3, "2026-12-17", food)));
        var scientific = read(client.postJson("/api/purchases", purchase(card, "Notação", "1E+2", 1, "2026-12-17",
                food)));

        assertThat(thirds.get("amount").asString()).isEqualTo("100.00");
        assertThat(installments(thirds)).containsExactly("1 33.34 2027-01", "2 33.33 2027-02", "3 33.33 2027-03");
        assertThat(scientific.get("amount").asString()).isEqualTo("100.00");
        assertThat(installments(scientific)).containsExactly("1 100.00 2027-01");
    }

    @Test
    void purchaseOnTheClosingDayGoesToTheNextInvoice() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Fechamento", 21, 5);
        var food = categoryId(client, "Alimentação");

        var before = read(client.postJson("/api/purchases", purchase(card, "Antes", "10", 1, "2026-12-20", food)));
        var onClosing = read(client.postJson("/api/purchases", purchase(card, "No dia", "10", 1, "2026-12-21", food)));

        assertThat(installments(before)).containsExactly("1 10.00 2027-01");
        assertThat(installments(onClosing)).containsExactly("1 10.00 2027-02");
    }

    @Test
    void inShortMonthsAnInvoiceMayBeDueOnItsClosingDay() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Fim do mês", 30, 31);
        var food = categoryId(client, "Alimentação");

        var response = client.postJson("/api/purchases", purchase(card, "Notebook", "1200", 12, "2026-12-17", food));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var rows = jdbcTemplate.query("SELECT due_month, closing_on <= due_on AS ordered FROM invoices"
                + " WHERE card_id = ? ORDER BY due_month",
                (row, n) -> row.getObject("due_month", LocalDate.class) + " " + row.getBoolean("ordered"),
                UUID.fromString(card));
        assertThat(rows).containsExactlyElementsOf(IntStream.range(0, 12)
                .mapToObj(m -> LocalDate.of(2026, 12, 1).plusMonths(m) + " true").toList());
        assertThat(invoices(card)).contains("2027-02-01 closes 2027-02-28 due 2027-02-28 total 100.00",
                "2027-04-01 closes 2027-04-30 due 2027-04-30 total 100.00");
    }

    @Test
    void twoPurchasesInTheSameMonthShareAnInvoice() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");

        var first = read(client.postJson("/api/purchases", purchase(card, "Mercado", "50.00", 1, "2026-12-10", food)));
        var second = read(client.postJson("/api/purchases", purchase(card, "Feira", "25.50", 1, "2026-12-17", food)));

        assertThat(second.get("installments").get(0).get("invoiceId").asString())
                .isEqualTo(first.get("installments").get(0).get("invoiceId").asString());
        assertThat(invoices(card)).containsExactly("2027-01-01 closes 2026-12-25 due 2027-01-05 total 75.50");
    }

    @Test
    void purchaseWaitsForTheInvoiceLockAndRecreatesAnInvoiceRemovedMeanwhile() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var empty = jdbcTemplate.queryForObject("INSERT INTO invoices (user_id, card_id, due_month, closing_on, due_on)"
                + " VALUES (?, ?, DATE '2027-01-01', DATE '2026-12-25', DATE '2027-01-05') RETURNING id", UUID.class,
                userId(client), UUID.fromString(card));
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "invoices", empty.toString())) {
            var created = executor.submit(() -> client.postJson("/api/purchases",
                    purchase(card, "Mercado", "50", 1, "2026-12-17", food)));
            RowLock.awaitWaiters(jdbcTemplate, "invoices", 1);
            lock.execute("DELETE FROM invoices WHERE id = ?::uuid");
            lock.commit();

            var response = created.get();
            assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
            var invoiceId = read(response).get("installments").get(0).get("invoiceId").asString();
            assertThat(invoiceId).isNotEqualTo(empty.toString());
            assertThat(invoiceIdsByMonth(card)).containsExactly(Map.entry("2027-01-01", invoiceId));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void validatesEachFieldAndCreatesNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var salary = categoryId(client, "Salário");
        var archivedCategory = archivedCategory(client, "Antiga");

        assertError(client.postJson("/api/purchases", purchase(card, "", "10", 1, "2026-12-17", food)),
                "description", "Informe uma descrição.");
        assertError(client.postJson("/api/purchases", purchase(card, "   ", "10", 1, "2026-12-17", food)),
                "description", "Informe uma descrição.");
        assertError(client.postJson("/api/purchases", purchase(card, "a".repeat(121), "10", 1, "2026-12-17", food)),
                "description", "A descrição deve ter no máximo 120 caracteres.");
        assertError(client.postJson("/api/purchases", purchase(card, "O\nk", "10", 1, "2026-12-17", food)),
                "description", "Remova os caracteres inválidos.");
        for (var amount : List.of("0", "-1", "1.234", "10000000000")) {
            assertError(client.postJson("/api/purchases", purchase(card, "Ok", amount, 1, "2026-12-17", food)),
                    "amount", AMOUNT);
        }
        assertError(client.postJson("/api/purchases", without(purchase(card, "Ok", "10", 1, "2026-12-17", food),
                "amount")), "amount", AMOUNT);
        for (var count : List.of(0, 25, -1)) {
            assertError(client.postJson("/api/purchases", purchase(card, "Ok", "10", count, "2026-12-17", food)),
                    "installmentCount", COUNT);
        }
        assertError(client.postJson("/api/purchases", without(purchase(card, "Ok", "10", 1, "2026-12-17", food),
                "installmentCount")), "installmentCount", COUNT);
        assertError(client.postJson("/api/purchases", purchase(card, "Ok", "0.02", 3, "2026-12-17", food)),
                "installmentCount", CENT);
        assertError(client.postJson("/api/purchases", purchase(card, "Ok", "0.23", 24, "2026-12-17", food)),
                "installmentCount", CENT);
        for (var date : List.of("0202-12-17", "1999-12-31")) {
            assertError(client.postJson("/api/purchases", purchase(card, "Ok", "10", 1, date, food)), "purchasedOn",
                    DATE);
        }
        assertError(client.postJson("/api/purchases", without(purchase(card, "Ok", "10", 1, "2026-12-17", food),
                "purchasedOn")), "purchasedOn", DATE);
        assertError(client.postJson("/api/purchases", purchase(card, "Ok", "10", 1, "2026-12-22", food)),
                "purchasedOn", FUTURE);
        assertError(client.postJson("/api/purchases", purchase(card, "Ok", "10", 1, "2026-12-17", salary)),
                "categoryId", EXPENSE_CATEGORY);
        assertError(client.postJson("/api/purchases", purchase(card, "Ok", "10", 1, "2026-12-17", archivedCategory)),
                "categoryId", "Esta categoria está arquivada.");
        assertError(client.postJson("/api/purchases",
                purchase(card, "Ok", "10", 1, "2026-12-17", UUID.randomUUID().toString())), "categoryId", CATEGORY);
        assertError(client.postJson("/api/purchases", without(purchase(card, "Ok", "10", 1, "2026-12-17", food),
                "categoryId")), "categoryId", CATEGORY);
        assertError(client.postJson("/api/purchases",
                purchase(UUID.randomUUID().toString(), "Ok", "10", 1, "2026-12-17", food)), "cardId", CARD);
        assertError(client.postJson("/api/purchases", without(purchase(card, "Ok", "10", 1, "2026-12-17", food),
                "cardId")), "cardId", CARD);
        assertThat(client.postJson("/api/purchases", "{\"description\":").statusCode()).isEqualTo(400);

        assertThat(purchaseCount(client)).isZero();
        assertThat(invoices(card)).isEmpty();
        assertThat(client.postJson("/api/purchases", purchase(card, "a".repeat(120), "0.24", 24, "2026-12-21", food))
                .statusCode()).isEqualTo(201);
    }

    @Test
    void atTenInTheEveningTodayIsStillTheBrazilianDay() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        clock.set(LocalDateTime.of(2026, 12, 21, 22, 0));

        var today = client.postJson("/api/purchases", purchase(card, "Hoje", "10", 1, "2026-12-21", food));
        var tomorrow = client.postJson("/api/purchases", purchase(card, "Amanhã", "10", 1, "2026-12-22", food));

        assertThat(today.statusCode()).isEqualTo(201);
        assertError(tomorrow, "purchasedOn", FUTURE);
    }

    @Test
    void updateValidatesLikeCreateAndChangesNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var created = read(client.postJson("/api/purchases", purchase(card, "Base", "30", 3, "2026-12-17", food)));
        var path = "/api/purchases/" + created.get("id").asString();

        assertError(client.putJson(path, edit(card, "", "30", 3, "2026-12-17", food, 0)), "description",
                "Informe uma descrição.");
        assertError(client.putJson(path, edit(card, "Base", "0", 3, "2026-12-17", food, 0)), "amount", AMOUNT);
        assertError(client.putJson(path, edit(card, "Base", "30", 25, "2026-12-17", food, 0)), "installmentCount",
                COUNT);
        assertError(client.putJson(path, edit(card, "Base", "0.01", 2, "2026-12-17", food, 0)), "installmentCount",
                CENT);
        assertError(client.putJson(path, edit(card, "Base", "30", 3, "2026-12-22", food, 0)), "purchasedOn", FUTURE);
        assertError(client.putJson(path, edit(card, "Base", "30", 3, "2026-12-17", categoryId(client, "Salário"), 0)),
                "categoryId", EXPENSE_CATEGORY);
        assertError(client.putJson(path, edit(UUID.randomUUID().toString(), "Base", "30", 3, "2026-12-17", food, 0)),
                "cardId", CARD);

        assertThat(read(client.get(path))).isEqualTo(created);
        assertThat(invoices(card)).hasSize(3);
    }

    @Test
    void archivedCardIsRefusedButAnExistingPurchaseOnItCanStillBeEdited() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Antigo", 25, 5);
        var food = categoryId(client, "Alimentação");
        var created = read(client.postJson("/api/purchases", purchase(card, "Antes", "30", 1, "2026-12-17", food)));
        var path = "/api/purchases/" + created.get("id").asString();
        archive(client, card, "Antigo", 25, 5);
        var otherArchived = card(client, "Outro", 25, 5);
        archive(client, otherArchived, "Outro", 25, 5);

        var onCreate = client.postJson("/api/purchases", purchase(card, "Nova", "10", 1, "2026-12-17", food));
        var edited = client.putJson(path, edit(card, "Depois", "40", 2, "2026-12-17", food, 0));
        var switched = client.putJson(path, edit(otherArchived, "Depois", "40", 2, "2026-12-17", food, 1));

        assertError(onCreate, "cardId", ARCHIVED_CARD);
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(read(edited).get("description").asString()).isEqualTo("Depois");
        assertThat(installments(read(edited))).containsExactly("1 20.00 2027-01", "2 20.00 2027-02");
        assertError(switched, "cardId", ARCHIVED_CARD);
        assertThat(read(client.get(path)).get("cardId").asString()).isEqualTo(card);
        assertThat(invoices(otherArchived)).isEmpty();
    }

    @Test
    void editingFromThreeToTwoInstallmentsRemovesTheThirdInvoiceWhenEmpty() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(card, "TV", "300", 3, "2026-12-17", food)))
                .get("id").asString();
        var before = invoiceIdsByMonth(card);

        var response = client.putJson("/api/purchases/" + id, edit(card, "TV", "300", 2, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var json = read(response);
        assertThat(json.get("installmentCount").asInt()).isEqualTo(2);
        assertThat(installments(json)).containsExactly("1 150.00 2027-01", "2 150.00 2027-02");
        assertThat(invoices(card)).containsExactly(
                "2027-01-01 closes 2026-12-25 due 2027-01-05 total 150.00",
                "2027-02-01 closes 2027-01-25 due 2027-02-05 total 150.00");
        assertThat(invoiceIdsByMonth(card)).containsEntry("2027-01-01", before.get("2027-01-01"))
                .containsEntry("2027-02-01", before.get("2027-02-01"));
        assertThat(read(client.get("/api/purchases/" + id))).isEqualTo(json);
    }

    @Test
    void editingFromThreeToTwoInstallmentsKeepsTheThirdInvoiceWhenAnotherPurchaseUsesIt() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(card, "TV", "300", 3, "2026-12-17", food)))
                .get("id").asString();
        client.postJson("/api/purchases", purchase(card, "Sofá", "90", 3, "2026-12-18", food));

        var response = client.putJson("/api/purchases/" + id, edit(card, "TV", "300", 2, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(invoices(card)).containsExactly(
                "2027-01-01 closes 2026-12-25 due 2027-01-05 total 180.00",
                "2027-02-01 closes 2027-01-25 due 2027-02-05 total 180.00",
                "2027-03-01 closes 2027-02-25 due 2027-03-05 total 30.00");
    }

    @Test
    void editingTheDateMovesTheInstallmentsAndRemovesTheInvoiceLeftBehind() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 20, 5);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(card, "TV", "200", 2, "2026-12-17", food)))
                .get("id").asString();

        var response = client.putJson("/api/purchases/" + id, edit(card, "TV", "200", 2, "2026-12-20", food, 0));

        assertThat(installments(read(response))).containsExactly("1 100.00 2027-02", "2 100.00 2027-03");
        assertThat(invoices(card)).containsExactly(
                "2027-02-01 closes 2027-01-20 due 2027-02-05 total 100.00",
                "2027-03-01 closes 2027-02-20 due 2027-03-05 total 100.00");
    }

    @Test
    void changingTheCardMovesTheInstallments() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", 25, 5);
        var inter = card(client, "Inter", 3, 10);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(nubank, "TV", "300", 3, "2026-12-17", food)))
                .get("id").asString();

        var response = client.putJson("/api/purchases/" + id, edit(inter, "TV", "300", 3, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("cardId").asString()).isEqualTo(inter);
        assertThat(installments(read(response))).containsExactly("1 100.00 2027-01", "2 100.00 2027-02",
                "3 100.00 2027-03");
        assertThat(invoices(nubank)).isEmpty();
        assertThat(invoices(inter)).containsExactly(
                "2027-01-01 closes 2027-01-03 due 2027-01-10 total 100.00",
                "2027-02-01 closes 2027-02-03 due 2027-02-10 total 100.00",
                "2027-03-01 closes 2027-03-03 due 2027-03-10 total 100.00");
    }

    @Test
    void deletingRemovesTheInstallmentsAndTheEmptyInvoices() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(card, "TV", "300", 3, "2026-12-17", food)))
                .get("id").asString();
        client.postJson("/api/purchases", purchase(card, "Pão", "10", 1, "2026-12-18", food));

        var first = client.delete("/api/purchases/" + id);
        var second = client.delete("/api/purchases/" + id);

        assertThat(first.statusCode()).isEqualTo(204);
        assertThat(second.statusCode()).isEqualTo(404);
        assertThat(read(second).get("detail").asString()).isEqualTo(NOT_FOUND);
        assertThat(client.get("/api/purchases/" + id).statusCode()).isEqualTo(404);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM installments WHERE purchase_id = ?",
                Integer.class, UUID.fromString(id))).isZero();
        assertThat(invoices(card)).containsExactly("2027-01-01 closes 2026-12-25 due 2027-01-05 total 10.00");
    }

    @Test
    void cardWithPurchasesCannotBeDeleted() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var id = read(client.postJson("/api/purchases", purchase(card, "TV", "300", 3, "2026-12-17", food)))
                .get("id").asString();

        var refused = client.delete("/api/cards/" + card);

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(read(refused).get("detail").asString())
                .isEqualTo("Este cartão tem compras. Arquive-o em vez de excluir.");
        assertThat(client.get("/api/cards/" + card).statusCode()).isEqualTo(200);
        assertThat(client.delete("/api/purchases/" + id).statusCode()).isEqualTo(204);
        assertThat(client.delete("/api/cards/" + card).statusCode()).isEqualTo(204);
    }

    @Test
    void purchaseOnACardDeletedMeanwhileIsRefusedAsAnUnknownCard() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "credit_cards", card)) {
            var created = executor.submit(() -> client.postJson("/api/purchases",
                    purchase(card, "Mercado", "50", 1, "2026-12-17", food)));
            RowLock.awaitWaiters(jdbcTemplate, "invoices", 1);
            lock.execute("DELETE FROM credit_cards WHERE id = ?::uuid");
            lock.commit();

            assertError(created.get(), "cardId", CARD);
            assertThat(purchaseCount(client)).isZero();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void unknownPurchaseAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", 25, 5);
        var food = categoryId(client, "Alimentação");
        var path = "/api/purchases/" + UUID.randomUUID();

        var get = client.get(path);
        assertThat(get.statusCode()).isEqualTo(404);
        assertThat(read(get).get("detail").asString()).isEqualTo(NOT_FOUND);
        assertThat(client.putJson(path, edit(card, "X", "1", 1, "2026-12-17", food, 0)).statusCode()).isEqualTo(404);
        assertThat(client.delete(path).statusCode()).isEqualTo(404);
        assertThat(client.get("/api/purchases/not-a-uuid").statusCode()).isEqualTo(400);
    }

    @Test
    void usersNeverSeeOrUseEachOthersPurchasesCardsOrCategories() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaCard = card(ana, "Da Ana", 25, 5);
        var anaFood = categoryId(ana, "Alimentação");
        var anaPurchase = read(ana.postJson("/api/purchases", purchase(anaCard, "Da Ana", "300", 3, "2026-12-17",
                anaFood)));
        var path = "/api/purchases/" + anaPurchase.get("id").asString();
        var biaCard = card(bia, "Da Bia", 25, 5);
        var biaFood = categoryId(bia, "Alimentação");
        var biaPurchase = read(bia.postJson("/api/purchases", purchase(biaCard, "Da Bia", "10", 1, "2026-12-17",
                biaFood)));
        var biaPath = "/api/purchases/" + biaPurchase.get("id").asString();

        assertThat(bia.get(path).statusCode()).isEqualTo(404);
        assertThat(bia.putJson(path, edit(biaCard, "Invadida", "1", 1, "2026-12-17", biaFood, 0)).statusCode())
                .isEqualTo(404);
        assertThat(bia.delete(path).statusCode()).isEqualTo(404);
        assertError(bia.postJson("/api/purchases", purchase(anaCard, "Roubada", "1", 1, "2026-12-17", biaFood)),
                "cardId", CARD);
        assertError(bia.postJson("/api/purchases", purchase(biaCard, "Roubada", "1", 1, "2026-12-17", anaFood)),
                "categoryId", CATEGORY);
        assertError(bia.putJson(biaPath, edit(anaCard, "Da Bia", "10", 1, "2026-12-17", biaFood, 0)), "cardId",
                CARD);
        assertError(bia.putJson(biaPath, edit(biaCard, "Da Bia", "10", 1, "2026-12-17", anaFood, 0)), "categoryId",
                CATEGORY);

        assertThat(read(ana.get(path))).isEqualTo(anaPurchase);
        assertThat(read(bia.get(biaPath))).isEqualTo(biaPurchase);
        assertThat(invoices(anaCard)).hasSize(3);
        assertThat(invoices(biaCard)).hasSize(1);
    }

    @Test
    void databaseRejectsAnotherUsersInvoiceAndAnIncomeCategory() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaId = userId(ana);
        var biaId = userId(bia);
        var anaCard = UUID.fromString(card(ana, "Da Ana", 25, 5));
        var biaCard = card(bia, "Da Bia", 25, 5);
        var anaFood = UUID.fromString(categoryId(ana, "Alimentação"));
        var anaSalary = UUID.fromString(categoryId(ana, "Salário"));
        read(bia.postJson("/api/purchases", purchase(biaCard, "Da Bia", "10", 1, "2026-12-17",
                categoryId(bia, "Alimentação"))));
        var biaInvoice = UUID.fromString(invoiceIdsByMonth(biaCard).get("2027-01-01"));
        var anaInvoice = insertInvoice(anaId, anaCard, "2027-01-01");
        var anaPurchase = insertPurchase(anaId, anaCard, anaFood, "EXPENSE");

        insertInstallment(anaId, anaPurchase, anaInvoice, 1);

        assertThatThrownBy(() -> insertInstallment(anaId, anaPurchase, biaInvoice, 2))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertInstallment(biaId, anaPurchase, biaInvoice, 2))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertPurchase(anaId, anaCard, anaSalary, "EXPENSE"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertPurchase(anaId, anaCard, anaSalary, "INCOME"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertInvoice(anaId, anaCard, "2027-02-02"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertInvoice(anaId, anaCard, "2027-01-01"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertInvoice(biaId, anaCard, "2027-05-01"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM card_purchases WHERE user_id = ?",
                Integer.class, anaId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM installments WHERE user_id = ?",
                Integer.class, anaId)).isEqualTo(1);
    }

    @Test
    void requiresSession() {
        var anonymous = new ApiClient(port);
        var path = "/api/purchases/" + UUID.randomUUID();

        assertThat(anonymous.postJson("/api/purchases", "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.get(path).statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson(path, "{}").statusCode()).isEqualTo(401);
        assertThat(anonymous.delete(path).statusCode()).isEqualTo(401);
    }

    private UUID insertInvoice(UUID userId, UUID cardId, String dueMonth) {
        return jdbcTemplate.queryForObject("INSERT INTO invoices (user_id, card_id, due_month, closing_on, due_on)"
                + " VALUES (?, ?, ?::date, ?::date - 10, ?::date + 4) RETURNING id", UUID.class, userId, cardId,
                dueMonth, dueMonth, dueMonth);
    }

    private UUID insertPurchase(UUID userId, UUID cardId, UUID categoryId, String type) {
        return jdbcTemplate.queryForObject("INSERT INTO card_purchases (user_id, card_id, category_id, type,"
                + " description, amount, installment_count, purchased_on) VALUES (?, ?, ?, ?, 'SQL', 10.00, 2,"
                + " DATE '2026-12-17') RETURNING id", UUID.class, userId, cardId, categoryId, type);
    }

    private void insertInstallment(UUID userId, UUID purchaseId, UUID invoiceId, int number) {
        jdbcTemplate.update("INSERT INTO installments (user_id, purchase_id, invoice_id, number, amount)"
                + " VALUES (?, ?, ?, ?, 5.00)", userId, purchaseId, invoiceId, number);
    }

    /** Each invoice of the card as "due month closes ... due ... total ...", by due month. */
    private List<String> invoices(String cardId) {
        return jdbcTemplate.query("SELECT i.due_month, i.closing_on, i.due_on,"
                + " (SELECT coalesce(sum(n.amount), 0) FROM installments n WHERE n.invoice_id = i.id) AS total"
                + " FROM invoices i WHERE i.card_id = ? ORDER BY i.due_month",
                (row, n) -> row.getObject("due_month", LocalDate.class) + " closes "
                        + row.getObject("closing_on", LocalDate.class) + " due "
                        + row.getObject("due_on", LocalDate.class) + " total "
                        + row.getBigDecimal("total").toPlainString(),
                UUID.fromString(cardId));
    }

    private Map<String, String> invoiceIdsByMonth(String cardId) {
        var ids = new LinkedHashMap<String, String>();
        jdbcTemplate.query("SELECT due_month, id FROM invoices WHERE card_id = ? ORDER BY due_month",
                row -> {
                    ids.put(row.getObject("due_month", LocalDate.class).toString(), row.getString("id"));
                }, UUID.fromString(cardId));
        return ids;
    }

    private int purchaseCount(ApiClient client) throws Exception {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM card_purchases WHERE user_id = ?", Integer.class,
                userId(client));
    }

    /** Each installment as "number amount dueMonth". */
    private static List<String> installments(JsonNode purchase) {
        var list = new ArrayList<String>();
        purchase.get("installments").forEach(i -> list.add(i.get("number").asInt() + " "
                + i.get("amount").asString() + " " + i.get("dueMonth").asString()));
        return list;
    }

    private static String card(ApiClient client, String name, int closingDay, int dueDay) throws Exception {
        var response = client.postJson("/api/cards", JSON.writeValueAsString(
                Map.of("name", name, "limit", "5000.00", "closingDay", closingDay, "dueDay", dueDay)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return read(response).get("id").asString();
    }

    /** The card was just created, so its version is 0. */
    private static void archive(ApiClient client, String cardId, String name, int closingDay, int dueDay) {
        var response = client.putJson("/api/cards/" + cardId, JSON.writeValueAsString(Map.of("name", name, "limit",
                "5000.00", "closingDay", closingDay, "dueDay", dueDay, "archived", true, "version", 0)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    private static String archivedCategory(ApiClient client, String name) throws Exception {
        var id = read(client.postJson("/api/categories",
                "{\"name\":\"" + name + "\",\"type\":\"EXPENSE\",\"color\":\"#112233\"}")).get("id").asString();
        var archived = client.putJson("/api/categories/" + id,
                "{\"name\":\"" + name + "\",\"color\":\"#112233\",\"archived\":true,\"version\":0}");
        assertThat(archived.statusCode()).isEqualTo(200);
        return id;
    }

    private static String purchase(String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId) {
        return JSON.writeValueAsString(Map.of("cardId", cardId, "description", description, "amount", amount,
                "installmentCount", installmentCount, "purchasedOn", purchasedOn, "categoryId", categoryId));
    }

    /** The body of an edit made from the given version of the purchase. */
    private static String edit(String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId, long version) {
        return purchase(cardId, description, amount, installmentCount, purchasedOn, categoryId)
                .replaceFirst("}$", ",\"version\":" + version + "}");
    }

    private static String without(String json, String field) throws Exception {
        var node = (tools.jackson.databind.node.ObjectNode) JSON.readTree(json);
        node.remove(field);
        return JSON.writeValueAsString(node);
    }

    private static UUID userId(ApiClient client) throws Exception {
        return UUID.fromString(read(client.get("/api/auth/me")).get("id").asString());
    }

    private static JsonNode read(HttpResponse<String> response) throws Exception {
        return JSON.readTree(response.body());
    }

    private static void assertError(HttpResponse<String> response, String field, String message) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var errors = read(response).get("errors");
        assertThat(errors).as(response.body()).isNotNull();
        assertThat(errors.get(field)).as(response.body()).isNotNull();
        assertThat(errors.get(field).asString()).isEqualTo(message);
    }
}
