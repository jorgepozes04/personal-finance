package com.personalfinance.dashboard;

import static com.personalfinance.dashboard.DashboardTestSupport.agenda;
import static com.personalfinance.dashboard.DashboardTestSupport.buy;
import static com.personalfinance.dashboard.DashboardTestSupport.card;
import static com.personalfinance.dashboard.DashboardTestSupport.invoiceOf;
import static com.personalfinance.dashboard.DashboardTestSupport.pay;
import static com.personalfinance.dashboard.DashboardTestSupport.userId;
import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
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
class AgendaIT {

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
    void overdueAndUpcomingFollowToday() throws Exception {
        var client = ApiClient.loggedIn(port);
        var housing = categoryId(client, "Moradia");
        create(client, "Atrasada", "10.00", "2026-12-20", housing);
        create(client, "Hoje B", "20.00", "2026-12-21", housing);
        create(client, "Hoje A", "30.00", "2026-12-21", housing);
        create(client, "Daqui a sete dias", "40.00", "2026-12-28", categoryId(client, "Salário"));
        create(client, "Daqui a oito dias", "50.00", "2026-12-29", housing);
        var settled = create(client, "Paga", "60.00", "2026-12-20", housing);
        assertThat(client.putJson("/api/transactions/" + settled.get("id").asString() + "/settlement",
                "{\"settledOn\":\"2026-12-20\"}").statusCode()).isEqualTo(200);
        var rule = client.postJson(RULES, body("Academia", "70.00", 22, housing, "2026-12-01", null));
        assertThat(rule.statusCode()).as(rule.body()).isEqualTo(201);
        var occurrence = jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE user_id = ?"
                + " AND reference_month = DATE '2026-12-01'", UUID.class, userId(client));
        assertThat(client.putJson("/api/transactions/" + occurrence + "/skip", "").statusCode()).isEqualTo(200);

        var agenda = agenda(client);

        assertThat(items(agenda.get("overdue"))).containsExactly("TRANSACTION Atrasada 2026-12-20 10.00 EXPENSE");
        assertThat(items(agenda.get("upcoming"))).containsExactly(
                "TRANSACTION Hoje A 2026-12-21 30.00 EXPENSE",
                "TRANSACTION Hoje B 2026-12-21 20.00 EXPENSE",
                "TRANSACTION Daqui a sete dias 2026-12-28 40.00 INCOME");
        assertThat(agenda.get("overdue").get(0).get("id").asString()).isNotBlank();
        assertThat(agenda.get("committed").asString()).isEqualTo("0.00");
    }

    @Test
    void unpaidInvoicesAreOverdueOrUpcomingAndPaidOnesAreNot() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        var january = invoiceOf(buy(client, nubank, "Geladeira", "600.00", 3, "2026-12-17",
                categoryId(client, "Moradia")), 0);

        assertThat(items(agenda(client).get("upcoming"))).isEmpty();

        clock.set(LocalDateTime.of(2026, 12, 29, 12, 0));
        var upcoming = agenda(client);
        assertThat(items(upcoming.get("upcoming"))).containsExactly("INVOICE Nubank 2027-01-05 200.00 EXPENSE");
        assertThat(upcoming.get("upcoming").get(0).get("id").asString()).isEqualTo(january);
        assertThat(items(upcoming.get("overdue"))).isEmpty();

        clock.set(LocalDateTime.of(2027, 1, 6, 12, 0));
        var overdue = agenda(client);
        assertThat(items(overdue.get("overdue"))).containsExactly("INVOICE Nubank 2027-01-05 200.00 EXPENSE");
        assertThat(items(overdue.get("upcoming"))).isEmpty();

        pay(client, january, "2027-01-06");
        var paid = agenda(client);
        assertThat(items(paid.get("overdue"))).isEmpty();
        assertThat(items(paid.get("upcoming"))).isEmpty();
    }

    @Test
    void committedSumsUnpaidInvoicesDueAfterTheCurrentMonth() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        var january = invoiceOf(buy(client, nubank, "Geladeira", "600.00", 3, "2026-12-17",
                categoryId(client, "Moradia")), 0);

        assertThat(agenda(client).get("committed").asString()).isEqualTo("600.00");

        clock.set(LocalDateTime.of(2027, 1, 26, 12, 0));
        pay(client, january, "2027-01-06");

        assertThat(agenda(client).get("committed").asString()).isEqualTo("400.00");
    }

    @Test
    void todayIsTheBrazilianDate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var nubank = card(client, "Nubank", "5000.00", 25, 5);
        buy(client, nubank, "Geladeira", "600.00", 3, "2026-12-17", categoryId(client, "Moradia"));
        create(client, "Última do ano", "90.00", "2026-12-31", categoryId(client, "Moradia"));
        clock.set(LocalDateTime.of(2026, 12, 31, 22, 0));

        var agenda = agenda(client);

        assertThat(items(agenda.get("overdue"))).isEmpty();
        assertThat(items(agenda.get("upcoming"))).containsExactly(
                "TRANSACTION Última do ano 2026-12-31 90.00 EXPENSE", "INVOICE Nubank 2027-01-05 200.00 EXPENSE");
        assertThat(agenda.get("committed").asString()).isEqualTo("600.00");
    }

    @Test
    void anotherUsersItemsDoNotAppear() throws Exception {
        var client = ApiClient.loggedIn(port);
        var other = ApiClient.loggedIn(port);
        create(other, "Dele", "10.00", "2026-12-20", categoryId(other, "Moradia"));
        create(other, "Dele também", "10.00", "2026-12-22", categoryId(other, "Moradia"));
        buy(other, card(other, "Itaú", "5000.00", 10, 20), "TV", "300.00", 2, "2026-11-15",
                categoryId(other, "Lazer"));

        var agenda = agenda(client);

        assertThat(items(agenda.get("overdue"))).isEmpty();
        assertThat(items(agenda.get("upcoming"))).isEmpty();
        assertThat(agenda.get("committed").asString()).isEqualTo("0.00");
        assertThat(items(agenda(other).get("overdue"))).containsExactly(
                "TRANSACTION Dele 2026-12-20 10.00 EXPENSE", "INVOICE Itaú 2026-12-20 150.00 EXPENSE");
    }

    @Test
    void unauthenticatedAnswers401() {
        assertThat(new ApiClient(port).get("/api/dashboard/agenda").statusCode()).isEqualTo(401);
    }

    private static List<String> items(JsonNode list) {
        var items = new ArrayList<String>();
        for (var item : list) {
            items.add(item.get("kind").asString() + " " + item.get("description").asString() + " "
                    + item.get("dueOn").asString() + " " + item.get("amount").asString() + " "
                    + item.get("type").asString());
        }
        return items;
    }
}
