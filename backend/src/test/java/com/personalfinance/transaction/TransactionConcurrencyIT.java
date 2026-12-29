package com.personalfinance.transaction;

import static com.personalfinance.RowLock.awaitWaiters;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.get;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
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

/**
 * A test connection holds the row lock; the HTTP request is started meanwhile and the test waits until PostgreSQL
 * reports it waiting for that lock, so no sleep is used as synchronization.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TransactionConcurrencyIT {

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void settlementCommittedDuringAnUpdateSurvivesAndTheEditIsSaved() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Antes", "10", "2026-12-05", category).get("id").asString();
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "transactions", id)) {
            Future<HttpResponse<String>> update = executor.submit(() -> client.putJson("/api/transactions/" + id,
                    edit("Depois", "\"20\"", "2026-12-06", category, 0)));
            awaitWaiters(jdbcTemplate, "transactions", 1);
            lock.execute("UPDATE transactions SET status = 'SETTLED', settled_on = DATE '2026-12-04' WHERE id = ?::uuid");
            lock.commit();

            assertThat(update.get().statusCode()).isEqualTo(200);
        } finally {
            executor.shutdownNow();
        }

        var result = get(client, id);
        assertThat(result.get("description").asString()).isEqualTo("Depois");
        assertThat(result.get("amount").asString()).isEqualTo("20.00");
        assertThat(result.get("status").asString()).isEqualTo("SETTLED");
        assertThat(result.get("settledOn").asString()).isEqualTo("2026-12-04");
    }

    @Test
    void settlementDuringAnUpdateKeepsTheEditToo() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = create(client, "Antes", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "transactions", id)) {
            Future<HttpResponse<String>> settle = executor.submit(
                    () -> client.putJson("/api/transactions/" + id + "/settlement", "{\"settledOn\":\"2026-12-04\"}"));
            awaitWaiters(jdbcTemplate, "transactions", 1);
            lock.execute("UPDATE transactions SET description = 'Editada' WHERE id = ?::uuid");
            lock.commit();

            assertThat(settle.get().statusCode()).isEqualTo(200);
        } finally {
            executor.shutdownNow();
        }

        var result = get(client, id);
        assertThat(result.get("description").asString()).isEqualTo("Editada");
        assertThat(result.get("status").asString()).isEqualTo("SETTLED");
    }

    @Test
    void rowDeletedDuringADeleteAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = create(client, "Apagar", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();
        var executor = Executors.newCachedThreadPool();
        try (var lock = new RowLock(dataSource, "transactions", id)) {
            Future<HttpResponse<String>> delete = executor.submit(() -> client.delete("/api/transactions/" + id));
            awaitWaiters(jdbcTemplate, "transactions", 1);
            lock.execute("DELETE FROM transactions WHERE id = ?::uuid");
            lock.commit();

            assertThat(delete.get().statusCode()).isEqualTo(404);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void twoSimultaneousDeletesAnswer204And404() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = create(client, "Apagar", "10", "2026-12-05", categoryId(client, "Moradia")).get("id").asString();
        var executor = Executors.newCachedThreadPool();
        var statuses = new ArrayList<Integer>();
        try (var lock = new RowLock(dataSource, "transactions", id)) {
            Callable<HttpResponse<String>> delete = () -> client.delete("/api/transactions/" + id);
            var first = executor.submit(delete);
            var second = executor.submit(delete);
            awaitWaiters(jdbcTemplate, "transactions", 2);
            lock.commit();

            statuses.add(first.get().statusCode());
            statuses.add(second.get().statusCode());
        } finally {
            executor.shutdownNow();
        }

        assertThat(statuses).containsExactlyInAnyOrder(204, 404);
    }
}
