package com.personalfinance.card;

import static com.personalfinance.card.CardTestSupport.archive;
import static com.personalfinance.card.CardTestSupport.assertDetail;
import static com.personalfinance.card.CardTestSupport.assertError;
import static com.personalfinance.card.CardTestSupport.buy;
import static com.personalfinance.card.CardTestSupport.card;
import static com.personalfinance.card.CardTestSupport.editPurchase;
import static com.personalfinance.card.CardTestSupport.payment;
import static com.personalfinance.card.CardTestSupport.purchase;
import static com.personalfinance.card.CardTestSupport.read;
import static com.personalfinance.card.CardTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
class InvoiceIT {

    private static final String DATE = "Informe uma data válida.";
    private static final String FUTURE = "A data não pode estar no futuro.";
    private static final String NOT_CLOSED = "A fatura ainda não fechou.";
    private static final String BEFORE_CLOSING = "O pagamento não pode ser antes do fechamento da fatura.";
    private static final String NOT_FOUND = "Fatura não encontrada.";
    private static final String CARD_NOT_FOUND = "Cartão não encontrado.";
    private static final String LANDS_IN_PAID = "A compra cairia numa fatura já paga. Desfaça o pagamento dela antes.";
    private static final String LOCKED = "Esta compra está numa fatura paga. Desfaça o pagamento antes de alterá-la.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetClock() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void cardListsItsInvoicesByDueMonthWithTotals() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        buy(client, nubank, "Geladeira", "600", 3, "2026-12-17", food);
        buy(client, nubank, "Pão", "100", 1, "2026-12-18", food);

        var response = client.get("/api/cards/" + nubank + "/invoices");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var list = read(response);
        assertThat(summaries(list)).containsExactly(
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 300.00 OPEN",
                "Nubank 2027-02 closes 2027-01-25 due 2027-02-05 total 200.00 OPEN",
                "Nubank 2027-03 closes 2027-02-25 due 2027-03-05 total 200.00 OPEN");
        var first = list.get(0);
        assertThat(first.get("cardId").asString()).isEqualTo(nubank);
        assertThat(first.get("paidOn").isNull()).isTrue();
        assertThat(first.get("id").asString()).isNotBlank();
        assertThat(read(client.get("/api/invoices/" + first.get("id").asString())).get("total").asString())
                .isEqualTo("300.00");
    }

    @Test
    void monthListsTheInvoicesDueThatMonthOfEveryCardByCardName() throws Exception {
        var client = ApiClient.loggedIn(port);
        var food = categoryId(client, "Alimentação");
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        var inter = card(client, "inter", "5000.00", 3, 10);
        var old = card(client, "Antigo", "5000.00", 25, 5);
        buy(client, nubank, "Geladeira", "600", 3, "2026-12-17", food);
        buy(client, inter, "Livro", "50", 1, "2026-12-17", food);
        buy(client, old, "Velho", "10", 1, "2026-12-17", food);
        archive(client, old, "Antigo", "5000.00", 25, 5);

        var january = read(client.get("/api/invoices?month=2027-01"));
        var february = read(client.get("/api/invoices?month=2027-02"));
        var december = read(client.get("/api/invoices?month=2026-12"));

        assertThat(summaries(january)).containsExactly(
                "Antigo 2027-01 closes 2026-12-25 due 2027-01-05 total 10.00 OPEN",
                "inter 2027-01 closes 2027-01-03 due 2027-01-10 total 50.00 OPEN",
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 200.00 OPEN");
        assertThat(summaries(february)).containsExactly(
                "Nubank 2027-02 closes 2027-01-25 due 2027-02-05 total 200.00 OPEN");
        assertThat(december).isEmpty();
    }

    @Test
    void invalidMonthAnswers400() throws Exception {
        var client = ApiClient.loggedIn(port);

        for (var path : List.of("/api/invoices", "/api/invoices?month=", "/api/invoices?month=2026-13",
                "/api/invoices?month=abc", "/api/invoices?month=2026-1", "/api/invoices?month=1999-12",
                "/api/invoices?month=2101-01", "/api/invoices?month=%2B999999-12",
                "/api/invoices?month=-0001-12")) {
            assertThat(client.get(path).statusCode()).as(path).isEqualTo(400);
        }
        assertThat(client.get("/api/invoices?month=2000-01").statusCode()).isEqualTo(200);
        assertThat(client.get("/api/invoices?month=2100-12").statusCode()).isEqualTo(200);
    }

    @Test
    void unknownCardOrInvoiceAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var path = "/api/invoices/" + UUID.randomUUID();

        assertDetail(client.get("/api/cards/" + UUID.randomUUID() + "/invoices"), 404, CARD_NOT_FOUND);
        assertDetail(client.get(path), 404, NOT_FOUND);
        assertDetail(client.putJson(path + "/payment", payment("2026-12-21")), 404, NOT_FOUND);
        assertDetail(client.delete(path + "/payment"), 404, NOT_FOUND);
        assertThat(client.get("/api/invoices/not-a-uuid").statusCode()).isEqualTo(400);
    }

    @Test
    void detailListsInstallmentsByDateDescriptionAndNumber() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var home = categoryId(client, "Moradia");
        var tv = buy(client, card, "TV", "300", 3, "2026-12-17", food);
        buy(client, card, "Sofá", "90", 3, "2026-12-10", home);
        buy(client, card, "Arroz", "20", 2, "2026-12-17", food);
        var february = tv.get("installments").get(1).get("invoiceId").asString();

        var response = client.get("/api/invoices/" + february);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        var json = read(response);
        assertThat(json.get("id").asString()).isEqualTo(february);
        assertThat(json.get("cardName").asString()).isEqualTo("Nubank");
        assertThat(json.get("dueMonth").asString()).isEqualTo("2027-02");
        assertThat(json.get("total").asString()).isEqualTo("140.00");
        assertThat(json.get("status").asString()).isEqualTo("OPEN");
        var lines = new ArrayList<String>();
        json.get("installments").forEach(i -> lines.add(i.get("description").asString() + " "
                + i.get("purchasedOn").asString() + " " + i.get("number").asInt() + "/" + i.get("count").asInt()
                + " " + i.get("amount").asString() + " " + i.get("category").get("name").asString()));
        assertThat(lines).containsExactly(
                "Sofá 2026-12-10 2/3 30.00 Moradia",
                "Arroz 2026-12-17 2/2 10.00 Alimentação",
                "TV 2026-12-17 2/3 100.00 Alimentação");
        assertThat(json.get("installments").get(2).get("purchaseId").asString()).isEqualTo(tv.get("id").asString());
        assertThat(json.get("installments").get(2).get("category").get("id").asString()).isEqualTo(food);
    }

    @Test
    void statusFollowsTheClosingAndDueDatesInBrazil() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var id = buy(client, card, "TV", "300", 1, "2026-12-17", categoryId(client, "Alimentação"))
                .get("installments").get(0).get("invoiceId").asString();

        clock.set(LocalDateTime.of(2026, 12, 24, 22, 0));
        assertThat(status(client, id)).isEqualTo("OPEN");
        clock.set(LocalDateTime.of(2026, 12, 25, 0, 0));
        assertThat(status(client, id)).isEqualTo("CLOSED");
        clock.set(LocalDateTime.of(2027, 1, 5, 22, 0));
        assertThat(status(client, id)).isEqualTo("CLOSED");
        clock.set(LocalDateTime.of(2027, 1, 6, 0, 0));
        assertThat(status(client, id)).isEqualTo("OVERDUE");
        assertThat(client.putJson("/api/invoices/" + id + "/payment", payment("2027-01-06")).statusCode())
                .isEqualTo(200);
        assertThat(status(client, id)).isEqualTo("PAID");
        assertThat(summaries(read(client.get("/api/invoices?month=2027-01"))))
                .containsExactly("Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 300.00 PAID");
    }

    @Test
    void payingValidatesTheDateAndTheClosing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var id = buy(client, card, "TV", "300", 1, "2026-12-17", categoryId(client, "Alimentação"))
                .get("installments").get(0).get("invoiceId").asString();
        var path = "/api/invoices/" + id + "/payment";

        clock.set(LocalDateTime.of(2026, 12, 24, 22, 0));
        assertDetail(client.putJson(path, payment("2026-12-24")), 409, NOT_CLOSED);

        clock.set(LocalDateTime.of(2026, 12, 26, 22, 0));
        assertError(client.putJson(path, payment("2026-12-27")), "paidOn", FUTURE);
        assertError(client.putJson(path, payment(null)), "paidOn", DATE);
        assertError(client.putJson(path, "{}"), "paidOn", DATE);
        for (var date : List.of("1999-12-31", "0202-12-26")) {
            assertError(client.putJson(path, payment(date)), "paidOn", DATE);
        }
        assertThat(client.putJson(path, "{\"paidOn\":").statusCode()).isEqualTo(400);
        assertThat(read(client.get("/api/invoices/" + id)).get("paidOn").isNull()).isTrue();
        assertThat(client.putJson(path, payment("2026-12-26")).statusCode()).isEqualTo(200);
    }

    @Test
    void paymentDateCannotBeBeforeTheClosingDate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var id = buy(client, card, "TV", "300", 1, "2026-12-17", categoryId(client, "Alimentação"))
                .get("installments").get(0).get("invoiceId").asString();
        var path = "/api/invoices/" + id + "/payment";
        clock.set(LocalDateTime.of(2026, 12, 28, 12, 0));

        assertError(client.putJson(path, payment("2026-12-24")), "paidOn", BEFORE_CLOSING);
        assertThat(read(client.get("/api/invoices/" + id)).get("paidOn").isNull()).isTrue();

        var onClosing = client.putJson(path, payment("2026-12-25"));
        assertThat(onClosing.statusCode()).as(onClosing.body()).isEqualTo(200);
        assertThat(read(onClosing).get("paidOn").asString()).isEqualTo("2026-12-25");
    }

    @Test
    void payingCreatesNoTransactionAndCanBeRepeatedAndUndone() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var id = buy(client, card, "TV", "300", 3, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        var path = "/api/invoices/" + id + "/payment";
        var installmentsBefore = installmentRows(client);
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));

        var paid = client.putJson(path, payment("2026-12-26"));

        assertThat(paid.statusCode()).as(paid.body()).isEqualTo(200);
        var json = read(paid);
        assertThat(json.get("id").asString()).isEqualTo(id);
        assertThat(json.get("paidOn").asString()).isEqualTo("2026-12-26");
        assertThat(json.get("status").asString()).isEqualTo("PAID");
        assertThat(json.get("total").asString()).isEqualTo("100.00");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class,
                userId(client))).isZero();
        assertThat(installmentRows(client)).isEqualTo(installmentsBefore);

        var again = client.putJson(path, payment("2026-12-25"));
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(read(again).get("paidOn").asString()).isEqualTo("2026-12-25");
        assertThat(read(client.get("/api/invoices/" + id)).get("paidOn").asString()).isEqualTo("2026-12-25");

        var undone = client.delete(path);
        assertThat(undone.statusCode()).as(undone.body()).isEqualTo(200);
        assertThat(read(undone).get("paidOn").isNull()).isTrue();
        assertThat(read(undone).get("status").asString()).isEqualTo("CLOSED");
        var undoneAgain = client.delete(path);
        assertThat(undoneAgain.statusCode()).isEqualTo(200);
        assertThat(read(undoneAgain)).isEqualTo(read(undone));
        assertThat(installmentRows(client)).isEqualTo(installmentsBefore);

        var open = read(client.get("/api/cards/" + card + "/invoices")).get(1);
        var undoOpen = client.delete("/api/invoices/" + open.get("id").asString() + "/payment");
        assertThat(undoOpen.statusCode()).isEqualTo(200);
        assertThat(read(undoOpen)).isEqualTo(open);
    }

    @Test
    void purchaseInAPaidInvoiceIsLockedUntilThePaymentIsUndone() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
        var tv = buy(client, card, "TV", "300", 3, "2026-12-17", food);
        var later = buy(client, card, "Depois", "50", 1, "2026-12-26", food);
        var tvPath = "/api/purchases/" + tv.get("id").asString();
        var january = tv.get("installments").get(0).get("invoiceId").asString();
        assertThat(client.putJson("/api/invoices/" + january + "/payment", payment("2026-12-26")).statusCode())
                .isEqualTo(200);

        assertThat(read(client.get(tvPath)).get("locked").asBoolean()).isTrue();
        assertThat(read(client.get("/api/purchases/" + later.get("id").asString())).get("locked").asBoolean())
                .isFalse();
        assertDetail(client.putJson(tvPath, editPurchase(card, "TV nova", "300", 2, "2026-12-17", food, 0)), 409,
                LOCKED);
        assertDetail(client.delete(tvPath), 409, LOCKED);
        var unchanged = read(client.get(tvPath));
        assertThat(unchanged.get("description").asString()).isEqualTo("TV");
        assertThat(unchanged.get("installments")).hasSize(3);

        assertThat(client.delete("/api/invoices/" + january + "/payment").statusCode()).isEqualTo(200);

        assertThat(read(client.get(tvPath)).get("locked").asBoolean()).isFalse();
        var edited = client.putJson(tvPath, editPurchase(card, "TV nova", "300", 2, "2026-12-17", food, 0));
        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(read(edited).get("locked").asBoolean()).isFalse();
        assertThat(client.delete(tvPath).statusCode()).isEqualTo(204);
    }

    @Test
    void purchaseThatWouldLandInAPaidInvoiceIsRefusedAndCreatesNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
        var january = buy(client, card, "TV", "100", 1, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        var later = buy(client, card, "Depois", "50", 1, "2026-12-26", food);
        assertThat(client.putJson("/api/invoices/" + january + "/payment", payment("2026-12-26")).statusCode())
                .isEqualTo(200);
        var invoicesBefore = read(client.get("/api/cards/" + card + "/invoices"));

        assertDetail(client.postJson("/api/purchases", purchase(card, "Atrasada", "300", 3, "2026-12-20", food)),
                409, LANDS_IN_PAID);
        var laterPath = "/api/purchases/" + later.get("id").asString();
        assertDetail(client.putJson(laterPath, editPurchase(card, "Depois", "50", 1, "2026-12-20", food, 0)), 409,
                LANDS_IN_PAID);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM card_purchases WHERE user_id = ?",
                Integer.class, userId(client))).isEqualTo(2);
        assertThat(read(client.get("/api/cards/" + card + "/invoices"))).isEqualTo(invoicesBefore);
        assertThat(read(client.get(laterPath))).isEqualTo(later);
    }

    @Test
    void purchaseAfterTheStoredClosingSkipsAnInvoiceCreatedBeforeTheDaysChanged() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        buy(client, card, "TV", "100", 1, "2026-12-17", food);
        changeDays(client, card, 10, 20);
        clock.set(LocalDateTime.of(2026, 12, 30, 12, 0));

        var late = buy(client, card, "Depois", "30", 1, "2026-12-29", food);

        assertThat(late.get("installments").get(0).get("dueMonth").asString()).isEqualTo("2027-02");
        assertThat(summaries(read(client.get("/api/cards/" + card + "/invoices")))).containsExactly(
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 100.00 CLOSED",
                "Nubank 2027-02 closes 2027-02-10 due 2027-02-20 total 30.00 OPEN");
    }

    @Test
    void purchaseAfterTheStoredClosingOfAPaidInvoiceGoesToTheNextOne() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var january = buy(client, card, "TV", "100", 2, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        changeDays(client, card, 10, 20);
        clock.set(LocalDateTime.of(2026, 12, 30, 12, 0));
        assertThat(client.putJson("/api/invoices/" + january + "/payment", payment("2026-12-26")).statusCode())
                .isEqualTo(200);

        var response = client.postJson("/api/purchases", purchase(card, "Depois", "30", 1, "2026-12-29", food));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(read(response).get("installments").get(0).get("dueMonth").asString()).isEqualTo("2027-02");
        assertThat(summaries(read(client.get("/api/cards/" + card + "/invoices")))).containsExactly(
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 50.00 PAID",
                "Nubank 2027-02 closes 2027-01-25 due 2027-02-05 total 80.00 OPEN");
    }

    @Test
    void purchaseBeforeTheStoredClosingStillGoesToThatInvoiceAfterTheDaysChanged() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        buy(client, card, "TV", "100", 1, "2026-12-17", food);
        changeDays(client, card, 10, 20);
        clock.set(LocalDateTime.of(2026, 12, 30, 12, 0));

        var early = buy(client, card, "Antes", "30", 1, "2026-12-24", food);

        assertThat(early.get("installments").get(0).get("dueMonth").asString()).isEqualTo("2027-01");
        assertThat(summaries(read(client.get("/api/cards/" + card + "/invoices")))).containsExactly(
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 130.00 CLOSED");
    }

    @Test
    void editingAPurchaseToAfterTheStoredClosingSkipsThatInvoice() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        buy(client, card, "TV", "100", 1, "2026-12-17", food);
        var moved = buy(client, card, "Movida", "30", 1, "2026-12-18", food);
        changeDays(client, card, 10, 20);
        clock.set(LocalDateTime.of(2026, 12, 30, 12, 0));

        var edited = client.putJson("/api/purchases/" + moved.get("id").asString(),
                editPurchase(card, "Movida", "30", 1, "2026-12-29", food, 0));

        assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
        assertThat(read(edited).get("installments").get(0).get("dueMonth").asString()).isEqualTo("2027-02");
        assertThat(summaries(read(client.get("/api/cards/" + card + "/invoices")))).containsExactly(
                "Nubank 2027-01 closes 2026-12-25 due 2027-01-05 total 100.00 CLOSED",
                "Nubank 2027-02 closes 2027-02-10 due 2027-02-20 total 30.00 OPEN");
    }

    @Test
    void availableLimitIsTheLimitMinusTheUnpaidInvoices() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var spare = card(client, "Reserva", "1000.00", 25, 5);
        var small = card(client, "Pequeno", "100.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
        var january = buy(client, card, "TV", "600", 3, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        buy(client, small, "Excesso", "150.50", 1, "2026-12-17", food);

        assertThat(availableLimits(client)).containsExactly("Nubank 4400.00", "Pequeno -50.50", "Reserva 1000.00");
        assertThat(read(client.get("/api/cards/" + card)).get("availableLimit").asString()).isEqualTo("4400.00");
        assertThat(read(client.get("/api/cards/" + spare)).get("availableLimit").asString()).isEqualTo("1000.00");

        assertThat(client.putJson("/api/invoices/" + january + "/payment", payment("2026-12-26")).statusCode())
                .isEqualTo(200);
        assertThat(availableLimits(client)).containsExactly("Nubank 4600.00", "Pequeno -50.50", "Reserva 1000.00");
        var updated = client.putJson("/api/cards/" + card, "{\"name\":\"Nubank\",\"limit\":\"6000\","
                + "\"closingDay\":25,\"dueDay\":5,\"archived\":false,\"version\":" + version(client, card) + "}");
        assertThat(read(updated).get("availableLimit").asString()).isEqualTo("5600.00");

        assertThat(client.delete("/api/invoices/" + january + "/payment").statusCode()).isEqualTo(200);
        assertThat(read(client.get("/api/cards/" + card)).get("availableLimit").asString()).isEqualTo("5400.00");
    }

    @Test
    void invoiceOfAnArchivedCardCanStillBeViewedAndPaid() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Antigo", "5000.00", 25, 5);
        var id = buy(client, card, "TV", "100", 1, "2026-12-17", categoryId(client, "Alimentação"))
                .get("installments").get(0).get("invoiceId").asString();
        archive(client, card, "Antigo", "5000.00", 25, 5);
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));

        assertThat(read(client.get("/api/cards/" + card + "/invoices"))).hasSize(1);
        var paid = client.putJson("/api/invoices/" + id + "/payment", payment("2026-12-26"));

        assertThat(paid.statusCode()).as(paid.body()).isEqualTo(200);
        assertThat(read(paid).get("status").asString()).isEqualTo("PAID");
    }

    @Test
    void usersNeverSeeOrPayEachOthersInvoices() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var anaCard = card(ana, "Da Ana", "5000.00", 25, 5);
        var anaInvoice = buy(ana, anaCard, "Da Ana", "100", 1, "2026-12-17", categoryId(ana, "Alimentação"))
                .get("installments").get(0).get("invoiceId").asString();
        var biaCard = card(bia, "Da Bia", "5000.00", 25, 5);
        buy(bia, biaCard, "Da Bia", "10", 1, "2026-12-17", categoryId(bia, "Alimentação"));
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
        var path = "/api/invoices/" + anaInvoice;
        var before = read(ana.get(path));

        assertDetail(bia.get(path), 404, NOT_FOUND);
        assertDetail(bia.putJson(path + "/payment", payment("2026-12-26")), 404, NOT_FOUND);
        assertDetail(bia.delete(path + "/payment"), 404, NOT_FOUND);
        assertDetail(bia.get("/api/cards/" + anaCard + "/invoices"), 404, CARD_NOT_FOUND);

        assertThat(read(ana.get(path))).isEqualTo(before);
        assertThat(summaries(read(ana.get("/api/invoices?month=2027-01"))))
                .containsExactly("Da Ana 2027-01 closes 2026-12-25 due 2027-01-05 total 100.00 CLOSED");
        assertThat(ana.putJson(path + "/payment", payment("2026-12-26")).statusCode()).isEqualTo(200);
        assertDetail(bia.delete(path + "/payment"), 404, NOT_FOUND);
        assertThat(read(ana.get(path)).get("paidOn").asString()).isEqualTo("2026-12-26");
    }

    @Test
    void requiresSession() throws Exception {
        var anonymous = new ApiClient(port);
        var path = "/api/invoices/" + UUID.randomUUID();

        assertThat(anonymous.get("/api/invoices?month=2027-01").statusCode()).isEqualTo(401);
        assertThat(anonymous.get("/api/cards/" + UUID.randomUUID() + "/invoices").statusCode()).isEqualTo(401);
        assertThat(anonymous.get(path).statusCode()).isEqualTo(401);
        assertThat(anonymous.putJson(path + "/payment", payment("2026-12-21")).statusCode()).isEqualTo(401);
        assertThat(anonymous.delete(path + "/payment").statusCode()).isEqualTo(401);
    }

    private String status(ApiClient client, String invoiceId) {
        var response = client.get("/api/invoices/" + invoiceId);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return read(response).get("status").asString();
    }

    private List<String> installmentRows(ApiClient client) {
        return jdbcTemplate.query("SELECT invoice_id, purchase_id, number, amount FROM installments WHERE user_id = ?"
                + " ORDER BY purchase_id, number", (row, n) -> row.getString("invoice_id") + " "
                        + row.getString("purchase_id") + " " + row.getInt("number") + " "
                        + row.getBigDecimal("amount").toPlainString(), userId(client));
    }

    private static void changeDays(ApiClient client, String cardId, int closingDay, int dueDay) {
        var response = client.putJson("/api/cards/" + cardId, "{\"name\":\"Nubank\",\"limit\":\"5000.00\","
                + "\"closingDay\":" + closingDay + ",\"dueDay\":" + dueDay + ",\"archived\":false,"
                + "\"version\":" + version(client, cardId) + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    /** The current version of the card, as a form that loads it now would send. */
    private static long version(ApiClient client, String cardId) {
        return read(client.get("/api/cards/" + cardId)).get("version").asLong();
    }

    /** Each card as "name availableLimit", in the list's order. */
    private static List<String> availableLimits(ApiClient client) {
        var list = new ArrayList<String>();
        read(client.get("/api/cards")).forEach(c -> list.add(c.get("name").asString() + " "
                + c.get("availableLimit").asString()));
        return list;
    }

    /** Each invoice as "card dueMonth closes ... due ... total ... status". */
    private static List<String> summaries(JsonNode invoices) {
        var list = new ArrayList<String>();
        invoices.forEach(i -> list.add(i.get("cardName").asString() + " " + i.get("dueMonth").asString()
                + " closes " + i.get("closingOn").asString() + " due " + i.get("dueOn").asString()
                + " total " + i.get("total").asString() + " " + i.get("status").asString()));
        return list;
    }
}
