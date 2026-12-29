package com.personalfinance.card;

import static com.personalfinance.RowLock.awaitWaiters;
import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;
import com.personalfinance.RowLock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.card.validation.CardMessages;

/** Edits of cards against a row lock held by a test connection, as in {@code TransactionConcurrencyIT}. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CardConcurrencyIT {

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void cardDeletedDuringAnUpdateAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = CardTestSupport.card(client, "Antes", "1000", 5, 15);
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "credit_cards", id)) {
            Future<HttpResponse<String>> update = executor.submit(() -> client.putJson("/api/cards/" + id, edit()));
            awaitWaiters(jdbcTemplate, "credit_cards", 1);
            lock.execute("DELETE FROM credit_cards WHERE id = ?::uuid");
            lock.commit();

            var response = update.get();
            assertThat(response.statusCode()).as(response.body()).isEqualTo(404);
            assertThat(JSON.readTree(response.body()).get("detail").asString()).isEqualTo(CardMessages.NOT_FOUND);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void updateWaitsForAnotherUpdate() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = CardTestSupport.card(client, "Antes", "1000", 5, 15);
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "credit_cards", id)) {
            Future<HttpResponse<String>> update = executor.submit(() -> client.putJson("/api/cards/" + id, edit()));
            awaitWaiters(jdbcTemplate, "credit_cards", 1);
            // The write alone would wait too: the edit has to be waiting already when it reads the row.
            assertThat(jdbcTemplate.queryForObject("SELECT query FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                    + " AND datname = current_database()", String.class)).startsWithIgnoringCase("select");
            lock.commit();

            var response = update.get();
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(JSON.readTree(response.body()).get("name").asString()).isEqualTo("Depois");
        } finally {
            executor.shutdownNow();
        }
    }

    private static String edit() {
        return JSON.writeValueAsString(Map.of("name", "Depois", "limit", "2000", "closingDay", 6, "dueDay", 16,
                "archived", false, "version", 0));
    }
}
