package com.personalfinance.transaction;

import static com.personalfinance.transaction.TransactionTestSupport.body;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

/** At 22:00 in Brazil it is already the next day in UTC; "today" must still be the Brazilian day. */
@Import({ TestcontainersConfiguration.class, SettlementClockIT.FixedClock.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SettlementClockIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-18T01:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }
    }

    @LocalServerPort
    private int port;

    @Test
    void afterNineInTheEveningTodayIsStillTheLocalDay() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");

        var localDay = client.postJson("/api/transactions", body("Hoje", "10", "2026-12-17", category, "2026-12-17"));
        var utcDay = client.postJson("/api/transactions", body("Amanhã", "10", "2026-12-17", category, "2026-12-18"));

        assertThat(localDay.statusCode()).isEqualTo(201);
        assertThat(utcDay.statusCode()).isEqualTo(400);
        assertThat(read(utcDay).get("errors").get("settledOn").asString()).isEqualTo("A data não pode estar no futuro.");
    }
}
