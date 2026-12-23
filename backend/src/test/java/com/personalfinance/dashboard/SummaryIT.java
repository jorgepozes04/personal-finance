package com.personalfinance.dashboard;

import static com.personalfinance.dashboard.DashboardTestSupport.buy;
import static com.personalfinance.dashboard.DashboardTestSupport.card;
import static com.personalfinance.dashboard.DashboardTestSupport.invoiceOf;
import static com.personalfinance.dashboard.DashboardTestSupport.pay;
import static com.personalfinance.dashboard.DashboardTestSupport.summary;
import static com.personalfinance.dashboard.DashboardTestSupport.totals;
import static com.personalfinance.dashboard.DashboardTestSupport.userId;
import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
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
import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.transaction.TransactionTestSupport;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SummaryIT {

    private static final String ZERO = "0.00/0.00";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetClock() {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void monthAddsIncomeExpenseAndResultPlannedAndDone() throws Exception {
        var client = ApiClient.loggedIn(port);
        var salary = create(client, "Salário", "5000.00", "2026-12-05", categoryId(client, "Salário"));
        assertThat(client.putJson("/api/transactions/" + salary.get("id").asString() + "/settlement",
                "{\"settledOn\":\"2026-12-05\"}").statusCode()).isEqualTo(200);
        create(client, "Aluguel", "1500.00", "2026-12-28", categoryId(client, "Moradia"));

        var december = summary(client, "2026-12");

        assertThat(december.get("month").asString()).isEqualTo("2026-12");
        assertThat(totals(december, "income")).isEqualTo("5000.00/5000.00");
        assertThat(totals(december, "expense")).isEqualTo("1500.00/0.00");
        assertThat(totals(december, "result")).isEqualTo("3500.00/5000.00");
    }

    @Test
    void skippedOccurrenceCountsNowhere() throws Exception {
        var client = ApiClient.loggedIn(port);
        var response = client.postJson(RULES,
                body("Academia", "100.00", 10, categoryId(client, "Saúde"), "2026-12-01", null));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        assertThat(totals(summary(client, "2026-12"), "expense")).isEqualTo("100.00/0.00");
        var december = jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE user_id = ?"
                + " AND reference_month = DATE '2026-12-01'", UUID.class, userId(client));
        assertThat(client.putJson("/api/transactions/" + december + "/skip", "").statusCode()).isEqualTo(200);

        var summary = summary(client, "2026-12");

        assertThat(totals(summary, "expense")).isEqualTo(ZERO);
        assertThat(totals(summary, "result")).isEqualTo(ZERO);
    }

    @Test
    void cardInstallmentsCountInTheInvoiceDueMonthOnce() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        var purchase = buy(client, nubank, "Geladeira", "600.00", 3, "2026-12-17", categoryId(client, "Moradia"));
        var january = invoiceOf(purchase, 0);

        assertThat(totals(summary(client, "2027-01"), "expense")).isEqualTo("200.00/0.00");
        assertThat(totals(summary(client, "2027-02"), "expense")).isEqualTo("200.00/0.00");
        assertThat(totals(summary(client, "2027-03"), "expense")).isEqualTo("200.00/0.00");
        assertThat(totals(summary(client, "2026-12"), "expense")).isEqualTo(ZERO);
        var transactions = count(client);

        clock.set(LocalDateTime.of(2026, 12, 26, 12, 0));
        pay(client, january, "2026-12-26");

        assertThat(totals(summary(client, "2027-01"), "expense")).isEqualTo("200.00/200.00");
        assertThat(totals(summary(client, "2027-01"), "result")).isEqualTo("-200.00/-200.00");
        assertThat(totals(summary(client, "2027-02"), "expense")).isEqualTo("200.00/0.00");
        assertThat(totals(summary(client, "2026-12"), "expense")).isEqualTo(ZERO);
        assertThat(count(client)).isEqualTo(transactions);
    }

    @Test
    void settledInAnotherMonthCountsInItsDueMonth() throws Exception {
        var client = ApiClient.loggedIn(port);
        var response = client.postJson("/api/transactions", TransactionTestSupport.body("Luz", "80.00", "2026-11-30",
                categoryId(client, "Moradia"), "2026-12-01"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);

        assertThat(totals(summary(client, "2026-11"), "expense")).isEqualTo("80.00/80.00");
        assertThat(totals(summary(client, "2026-12"), "expense")).isEqualTo(ZERO);
    }

    @Test
    void anotherUsersDataIsNotCounted() throws Exception {
        var client = ApiClient.loggedIn(port);
        var other = ApiClient.loggedIn(port);
        create(other, "Salário", "3000.00", "2026-12-05", categoryId(other, "Salário"));
        create(other, "Aluguel", "900.00", "2026-12-10", categoryId(other, "Moradia"));
        buy(other, card(other, "Itaú", "5000.00", 10, 20), "TV", "300.00", 1, "2026-11-15",
                categoryId(other, "Lazer"));

        var december = summary(client, "2026-12");

        assertThat(totals(december, "income")).isEqualTo(ZERO);
        assertThat(totals(december, "expense")).isEqualTo(ZERO);
        assertThat(totals(december, "result")).isEqualTo(ZERO);
        assertThat(totals(summary(other, "2026-12"), "expense")).isEqualTo("1200.00/0.00");
    }

    @Test
    void invalidMonthAnswers400() {
        var client = ApiClient.loggedIn(port);

        for (var month : new String[] { "2026-13", "1999-12", "2101-01", "" }) {
            assertThat(client.get("/api/dashboard/summary?month=" + month).statusCode()).as(month).isEqualTo(400);
        }
        assertThat(client.get("/api/dashboard/summary").statusCode()).isEqualTo(400);
        assertThat(new ApiClient(port).get("/api/dashboard/summary?month=2026-12").statusCode()).isEqualTo(401);
    }

    private int count(ApiClient client) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM transactions WHERE user_id = ?", Integer.class,
                userId(client));
    }
}
