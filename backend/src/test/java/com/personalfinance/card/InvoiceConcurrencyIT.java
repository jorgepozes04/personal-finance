package com.personalfinance.card;

import static com.personalfinance.RowLock.awaitWaiters;
import static com.personalfinance.card.CardTestSupport.assertDetail;
import static com.personalfinance.card.CardTestSupport.buy;
import static com.personalfinance.card.CardTestSupport.card;
import static com.personalfinance.card.CardTestSupport.payment;
import static com.personalfinance.card.CardTestSupport.purchase;
import static com.personalfinance.card.CardTestSupport.read;
import static com.personalfinance.card.CardTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.RowLock;
import com.personalfinance.TestcontainersConfiguration;

/**
 * A test connection holds the invoice row and commits a payment or a purchase while the HTTP request waits for that
 * row, so no sleep is used as synchronization.
 */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class InvoiceConcurrencyIT {

    private static final String LANDS_IN_PAID = "A compra cairia numa fatura já paga. Desfaça o pagamento dela antes.";
    private static final String LOCKED = "Esta compra está numa fatura paga. Desfaça o pagamento antes de alterá-la.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void afterTheClosing() {
        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
    }

    @Test
    void purchaseWaitingWhileAPaymentCommitsIsRefusedAndAddsNoInstallment() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var invoice = buy(client, card, "TV", "100", 1, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "invoices", invoice)) {
            Future<HttpResponse<String>> created = executor.submit(() -> client.postJson("/api/purchases",
                    purchase(card, "Atrasada", "50", 1, "2026-12-20", food)));
            awaitWaiters(jdbcTemplate, "invoices", 1);
            lock.execute("UPDATE invoices SET paid_on = DATE '2026-12-26' WHERE id = ?::uuid");
            lock.commit();

            assertDetail(created.get(), 409, LANDS_IN_PAID);
        } finally {
            executor.shutdownNow();
        }

        assertThat(installmentCount(invoice)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM card_purchases WHERE user_id = ?",
                Integer.class, userId(client))).isEqualTo(1);
    }

    @Test
    void paymentWaitingWhileAPurchaseCommitsPaysTheInvoiceWithTheNewInstallment() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var invoice = buy(client, card, "TV", "100", 1, "2026-12-17", food)
                .get("installments").get(0).get("invoiceId").asString();
        var user = userId(client);
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "invoices", invoice)) {
            Future<HttpResponse<String>> paid = executor.submit(() -> client.putJson(
                    "/api/invoices/" + invoice + "/payment", payment("2026-12-26")));
            awaitWaiters(jdbcTemplate, "invoices", 1);
            // What a purchase does while it holds the invoice: its row and its installment.
            lock.execute("WITH p AS (INSERT INTO card_purchases (user_id, card_id, category_id, description, amount,"
                    + " installment_count, purchased_on) VALUES ('" + user + "', '" + card + "', '" + food
                    + "', 'Concorrente', 40.00, 1, DATE '2026-12-20') RETURNING id, user_id)"
                    + " INSERT INTO installments (user_id, purchase_id, invoice_id, number, amount)"
                    + " SELECT p.user_id, p.id, ?::uuid, 1, 40.00 FROM p");
            lock.commit();

            var response = paid.get();
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(read(response).get("status").asString()).isEqualTo("PAID");
            assertThat(read(response).get("total").asString()).isEqualTo("140.00");
        } finally {
            executor.shutdownNow();
        }

        var detail = read(client.get("/api/invoices/" + invoice));
        assertThat(detail.get("paidOn").asString()).isEqualTo("2026-12-26");
        assertThat(detail.get("installments")).hasSize(2);
    }

    @Test
    void deleteWaitingWhileAPaymentCommitsIsRefusedAndKeepsTheInstallment() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var tv = buy(client, card, "TV", "100", 1, "2026-12-17", categoryId(client, "Alimentação"));
        var invoice = tv.get("installments").get(0).get("invoiceId").asString();
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "invoices", invoice)) {
            Future<HttpResponse<String>> deleted = executor.submit(
                    () -> client.delete("/api/purchases/" + tv.get("id").asString()));
            awaitWaiters(jdbcTemplate, "invoices", 1);
            lock.execute("UPDATE invoices SET paid_on = DATE '2026-12-26' WHERE id = ?::uuid");
            lock.commit();

            assertDetail(deleted.get(), 409, LOCKED);
        } finally {
            executor.shutdownNow();
        }

        assertThat(installmentCount(invoice)).isEqualTo(1);
        assertThat(paidInvoicesWithoutInstallments(card)).isZero();
    }

    @Test
    void deleteAndPaymentAtTheSameTimeNeverLeaveAPaidInvoiceWithoutItsInstallment() throws Exception {
        var client = ApiClient.loggedIn(port);
        var card = card(client, "Nubank", "5000.00", 25, 5);
        var food = categoryId(client, "Alimentação");
        var executor = Executors.newCachedThreadPool();
        try {
            for (var round = 0; round < 10; round++) {
                var tv = buy(client, card, "TV", "100", 1, "2026-12-17", food);
                var purchaseId = tv.get("id").asString();
                var invoice = tv.get("installments").get(0).get("invoiceId").asString();
                var start = new CountDownLatch(1);
                Future<HttpResponse<String>> deleted = executor.submit(() -> {
                    start.await();
                    return client.delete("/api/purchases/" + purchaseId);
                });
                Future<HttpResponse<String>> paid = executor.submit(() -> {
                    start.await();
                    return client.putJson("/api/invoices/" + invoice + "/payment", payment("2026-12-26"));
                });
                start.countDown();

                var outcome = deleted.get().statusCode() + " " + paid.get().statusCode();
                assertThat(outcome).isIn("204 404", "409 200");
                assertThat(paidInvoicesWithoutInstallments(card)).isZero();
                if (outcome.equals("409 200")) {
                    assertThat(installmentCount(invoice)).isEqualTo(1);
                    assertThat(client.delete("/api/invoices/" + invoice + "/payment").statusCode()).isEqualTo(200);
                    assertThat(client.delete("/api/purchases/" + purchaseId).statusCode()).isEqualTo(204);
                }
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private int installmentCount(String invoiceId) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM installments WHERE invoice_id = ?", Integer.class,
                UUID.fromString(invoiceId));
    }

    private int paidInvoicesWithoutInstallments(String cardId) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM invoices i WHERE i.card_id = ?"
                + " AND i.paid_on IS NOT NULL AND NOT EXISTS (SELECT 1 FROM installments n WHERE n.invoice_id = i.id)",
                Integer.class, UUID.fromString(cardId));
    }
}
