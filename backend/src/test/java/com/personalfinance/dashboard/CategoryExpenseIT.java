package com.personalfinance.dashboard;

import static com.personalfinance.dashboard.DashboardTestSupport.buy;
import static com.personalfinance.dashboard.DashboardTestSupport.card;
import static com.personalfinance.dashboard.DashboardTestSupport.categories;
import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.dashboard.DashboardTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.Map;

import tools.jackson.databind.JsonNode;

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
class CategoryExpenseIT {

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
    void transactionsAndInstallmentsOfACategoryAddUp() throws Exception {
        var client = ApiClient.loggedIn(port);
        var food = categoryId(client, "Alimentação");
        create(client, "Mercado", "50.00", "2027-01-10", food);
        buy(client, card(client, "Nubank", "5000.00", 25, 5), "Fogão", "600.00", 3, "2026-12-17", food);

        var january = categories(client, "2027-01");

        assertThat(january).hasSize(1);
        assertThat(january.get(0).get("categoryId").asString()).isEqualTo(food);
        assertThat(january.get(0).get("name").asString()).isEqualTo("Alimentação");
        assertThat(january.get(0).get("color").asString()).isEqualTo("#ea580c");
        assertThat(january.get(0).get("amount").asString()).isEqualTo("250.00");
    }

    @Test
    void orderedByAmountThenName() throws Exception {
        var client = ApiClient.loggedIn(port);
        create(client, "Cinema", "40.00", "2027-01-10", categoryId(client, "Lazer"));
        create(client, "Ônibus", "40.00", "2027-01-11", categoryId(client, "Transporte"));
        create(client, "Aluguel", "900.00", "2027-01-05", categoryId(client, "Moradia"));
        create(client, "Curso", "40.00", "2027-01-12", categoryId(client, "Educação"));

        var names = names(categories(client, "2027-01"));

        assertThat(names).isEqualTo("Moradia,Educação,Lazer,Transporte");
    }

    @Test
    void incomeSkippedAndEmptyCategoriesAreLeftOut() throws Exception {
        var client = ApiClient.loggedIn(port);
        create(client, "Salário", "5000.00", "2026-12-05", categoryId(client, "Salário"));
        var rule = client.postJson(RULES, body("Academia", "100.00", 10, categoryId(client, "Saúde"), "2026-12-01", null));
        assertThat(rule.statusCode()).as(rule.body()).isEqualTo(201);
        var december = jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE user_id = ?"
                + " AND reference_month = DATE '2026-12-01'", UUID.class, userId(client));
        assertThat(client.putJson("/api/transactions/" + december + "/skip", "").statusCode()).isEqualTo(200);
        create(client, "Mercado", "30.00", "2026-12-07", categoryId(client, "Alimentação"));
        create(client, "Ônibus", "70.00", "2027-02-07", categoryId(client, "Transporte"));

        assertThat(names(categories(client, "2026-12"))).isEqualTo("Alimentação");
        assertThat(names(categories(client, "2026-11"))).isEmpty();
    }

    @Test
    void archivedCategoryStillAppears() throws Exception {
        var client = ApiClient.loggedIn(port);
        var leisure = categoryId(client, "Lazer");
        create(client, "Cinema", "40.00", "2027-01-10", leisure);
        var update = client.putJson("/api/categories/" + leisure, JSON.writeValueAsString(
                Map.of("name", "Lazer", "color", "#db2777", "archived", true, "version", 0)));
        assertThat(update.statusCode()).as(update.body()).isEqualTo(200);

        assertThat(names(categories(client, "2027-01"))).isEqualTo("Lazer");
    }

    @Test
    void anotherUsersDataIsNotCounted() throws Exception {
        var client = ApiClient.loggedIn(port);
        var other = ApiClient.loggedIn(port);
        create(other, "Aluguel", "900.00", "2027-01-10", categoryId(other, "Moradia"));
        buy(other, card(other, "Itaú", "5000.00", 10, 20), "TV", "300.00", 1, "2026-12-15",
                categoryId(other, "Lazer"));

        assertThat(categories(client, "2027-01")).isEmpty();
        assertThat(names(categories(other, "2027-01"))).isEqualTo("Moradia,Lazer");
    }

    @Test
    void invalidMonthAnswers400() {
        var client = ApiClient.loggedIn(port);

        for (var month : new String[] { "2026-13", "1999-12", "2101-01", "" }) {
            assertThat(client.get("/api/dashboard/categories?month=" + month).statusCode()).as(month).isEqualTo(400);
        }
        assertThat(client.get("/api/dashboard/categories").statusCode()).isEqualTo(400);
        assertThat(new ApiClient(port).get("/api/dashboard/categories?month=2026-12").statusCode()).isEqualTo(401);
    }

    private static String names(JsonNode categories) {
        var names = new java.util.ArrayList<String>();
        categories.forEach(category -> names.add(category.get("name").asString()));
        return String.join(",", names);
    }
}
