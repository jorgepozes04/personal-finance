package com.personalfinance.shared.exception;

import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.create;
import static com.personalfinance.transaction.TransactionTestSupport.edit;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.personalfinance.ApiClient;
import com.personalfinance.RowLock;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "app.database.lock-timeout=500ms")
class ConcurrencyFailureIT {

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Test
    void editWaitingTooLongForALockAnswers409() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var id = create(client, "Antes", "10", "2026-12-05", category).get("id").asString();
        var executor = Executors.newSingleThreadExecutor();
        try (var lock = new RowLock(dataSource, "transactions", id)) {
            Future<HttpResponse<String>> update = executor.submit(() -> client.putJson("/api/transactions/" + id,
                    edit("Depois", "\"20\"", "2026-12-06", category, 0)));

            // The lock is held until the answer arrives: the request has to give up by itself.
            var response = update.get(15, TimeUnit.SECONDS);

            assertThat(response.statusCode()).isEqualTo(409);
            assertThat(read(response).get("detail").asString())
                    .isEqualTo("Os dados mudaram enquanto você salvava. Tente de novo.");
        } finally {
            executor.shutdownNow();
        }
    }
}
