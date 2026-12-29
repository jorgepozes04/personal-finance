package com.personalfinance.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

/** The data is loaded at startup, on 2026-12-15, the day the internet bill is due. */
@Import({ TestcontainersConfiguration.class, DemoDataLoaderIT.FixedClock.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "app.demo-data=true")
class DemoDataLoaderIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Autowired
    private DemoDataLoader loader;

    @Autowired
    private Clock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-15T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @Test
    void theDemoUserLogsInAndSeesTheData() {
        var client = loggedIn();

        var summary = get(client, "/api/dashboard/summary?month=" + YearMonth.now(clock));
        assertThat(summary.get("expense").get("expected").asString()).isNotEqualTo("0.00");

        var cards = get(client, "/api/cards");
        assertThat(cards.size()).isEqualTo(1);
        assertThat(cards.get(0).get("name").asString()).isEqualTo("Cartão Roxo");
    }

    @Test
    void theChartHasTwelveMonthsAndSomethingIsComingUp() {
        var client = loggedIn();

        var evolution = get(client, "/api/dashboard/evolution?month=" + YearMonth.now(clock));
        assertThat(evolution.size()).isEqualTo(12);
        evolution.forEach(month -> assertThat(month.get("expense").asString()).isNotEqualTo("0.00"));

        var upcoming = get(client, "/api/dashboard/agenda").get("upcoming");
        assertThat(upcoming.valueStream().map(item -> item.get("description").asString()))
                .contains("Conta de água", "Seguro do carro");
    }

    @Test
    void onlyTheOccurrencesDueBeforeTodayAreSettled() {
        assertThat(jdbcTemplate.queryForList("SELECT description || ' ' || status FROM transactions"
                + " WHERE rule_id IS NOT NULL AND due_on < DATE '2027-01-01' ORDER BY due_on", String.class))
                .containsExactly("Salário SETTLED", "Aluguel SETTLED", "Internet PENDING", "Streaming PENDING");
    }

    @Test
    void theInvoicesAlreadyDueArePaid() {
        assertThat(count("invoices WHERE due_on < DATE '2026-12-15'")).isPositive();
        assertThat(count("invoices WHERE due_on < DATE '2026-12-15' AND paid_on IS DISTINCT FROM due_on")).isZero();
        assertThat(count("invoices WHERE due_on >= DATE '2026-12-15' AND paid_on IS NOT NULL")).isZero();
    }

    @Test
    void runningAgainChangesNothing() throws Exception {
        var before = rowCounts();

        loader.run(new DefaultApplicationArguments());

        assertThat(rowCounts()).isEqualTo(before);
    }

    private Map<String, Integer> rowCounts() {
        return Map.of("transactions", count("transactions"), "card_purchases", count("card_purchases"),
                "recurring_rules", count("recurring_rules"));
    }

    private int count(String from) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + from, Integer.class);
    }

    private ApiClient loggedIn() {
        var client = new ApiClient(port);
        var login = client.postForm("/api/auth/login",
                Map.of("email", "demo@example.com", "password", "demonstracao"));
        assertThat(login.statusCode()).as(login.body()).isEqualTo(204);
        return client;
    }

    private static JsonNode get(ApiClient client, String path) {
        var response = client.get(path);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }
}
