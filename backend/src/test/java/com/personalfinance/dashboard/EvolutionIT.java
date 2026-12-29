package com.personalfinance.dashboard;

import static com.personalfinance.dashboard.DashboardTestSupport.buy;
import static com.personalfinance.dashboard.DashboardTestSupport.card;
import static com.personalfinance.dashboard.DashboardTestSupport.evolution;
import static com.personalfinance.dashboard.DashboardTestSupport.figures;
import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.dashboard.DashboardTestSupport.userId;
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

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class EvolutionIT {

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
    void twelveMonthsEndingAtTheChosenOneOldestFirst() {
        var client = ApiClient.loggedIn(port);

        var months = evolution(client, "2027-01");

        assertThat(months).hasSize(12);
        assertThat(months.get(0).get("month").asString()).isEqualTo("2026-02");
        assertThat(months.get(11).get("month").asString()).isEqualTo("2027-01");
        for (var month : months) {
            assertThat(figures(months, month.get("month").asString())).isEqualTo("0.00/0.00/0.00");
        }
    }

    @Test
    void monthsAddTransactionsAndInstallments() throws Exception {
        var client = ApiClient.loggedIn(port);
        create(client, "Salário", "5000.00", "2026-12-05", categoryId(client, "Salário"));
        create(client, "Aluguel", "1500.00", "2026-12-28", categoryId(client, "Moradia"));
        buy(client, card(client, "Nubank", "5000.00", 25, 5), "Geladeira", "600.00", 3, "2026-12-17",
                categoryId(client, "Moradia"));

        var months = evolution(client, "2027-01");

        assertThat(figures(months, "2026-12")).isEqualTo("5000.00/1500.00/3500.00");
        assertThat(figures(months, "2027-01")).isEqualTo("0.00/200.00/-200.00");
        assertThat(figures(months, "2026-11")).isEqualTo("0.00/0.00/0.00");
    }

    @Test
    void entriesOutsideTheTwelveMonthsAreIgnored() throws Exception {
        var client = ApiClient.loggedIn(port);
        var salary = categoryId(client, "Salário");
        var housing = categoryId(client, "Moradia");
        var card = card(client, "Nubank", "5000.00", 25, 5);
        for (var date : new String[] { "2024-06-15", "2025-12-31", "2027-01-01", "2028-06-15" }) {
            create(client, "Salário", "5000.00", date, salary);
        }
        buy(client, card, "Geladeira", "600.00", 3, "2024-06-15", housing);
        // A purchase cannot be in the future: move the clock to record the later one.
        clock.set(LocalDateTime.of(2028, 6, 21, 12, 0));
        buy(client, card, "Fogão", "300.00", 1, "2028-06-15", housing);
        create(client, "Aluguel", "10.00", "2026-01-01", housing);
        create(client, "Aluguel", "20.00", "2026-12-31", housing);

        var months = evolution(client, "2026-12");

        assertThat(months).hasSize(12);
        assertThat(figures(months, "2026-01")).isEqualTo("0.00/10.00/-10.00");
        assertThat(figures(months, "2026-12")).isEqualTo("0.00/20.00/-20.00");
        for (int month = 2; month <= 11; month++) {
            assertThat(figures(months, "2026-%02d".formatted(month))).isEqualTo("0.00/0.00/0.00");
        }
    }

    @Test
    void skippedAndOtherUsersDataAreLeftOut() throws Exception {
        var client = ApiClient.loggedIn(port);
        var other = ApiClient.loggedIn(port);
        var rule = client.postJson(RULES, body("Academia", "100.00", 10, categoryId(client, "Saúde"), "2026-12-01", null));
        assertThat(rule.statusCode()).as(rule.body()).isEqualTo(201);
        var december = jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE user_id = ?"
                + " AND reference_month = DATE '2026-12-01'", UUID.class, userId(client));
        assertThat(client.putJson("/api/transactions/" + december + "/skip", "").statusCode()).isEqualTo(200);
        create(other, "Salário", "3000.00", "2026-12-05", categoryId(other, "Salário"));
        buy(other, card(other, "Itaú", "5000.00", 10, 20), "TV", "300.00", 1, "2026-11-15",
                categoryId(other, "Lazer"));

        var months = evolution(client, "2026-12");

        assertThat(figures(months, "2026-12")).isEqualTo("0.00/0.00/0.00");
        assertThat(figures(months, "2026-11")).isEqualTo("0.00/0.00/0.00");
        assertThat(figures(evolution(other, "2026-12"), "2026-12")).isEqualTo("3000.00/300.00/2700.00");
    }

    @Test
    void februaryAndLeapYear() throws Exception {
        var client = ApiClient.loggedIn(port);
        create(client, "Contador", "90.00", "2028-02-29", categoryId(client, "Outras despesas"));

        var months = evolution(client, "2028-03");

        assertThat(figures(months, "2028-02")).isEqualTo("0.00/90.00/-90.00");
        assertThat(figures(months, "2028-03")).isEqualTo("0.00/0.00/0.00");
    }

    @Test
    void invalidMonthAnswers400() {
        var client = ApiClient.loggedIn(port);

        for (var month : new String[] { "2026-13", "1999-12", "2101-01", "" }) {
            assertThat(client.get("/api/dashboard/evolution?month=" + month).statusCode()).as(month).isEqualTo(400);
        }
        assertThat(client.get("/api/dashboard/evolution").statusCode()).isEqualTo(400);
        assertThat(new ApiClient(port).get("/api/dashboard/evolution?month=2026-12").statusCode()).isEqualTo(401);
    }
}
