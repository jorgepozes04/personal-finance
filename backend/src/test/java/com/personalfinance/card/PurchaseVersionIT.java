package com.personalfinance.card;

import static com.personalfinance.card.CardTestSupport.archive;
import static com.personalfinance.card.CardTestSupport.buy;
import static com.personalfinance.card.CardTestSupport.card;
import static com.personalfinance.card.CardTestSupport.editPurchase;
import static com.personalfinance.card.CardTestSupport.purchase;
import static com.personalfinance.card.CardTestSupport.read;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class PurchaseVersionIT {

    private static final String STALE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";
    private static final String MISSING = "Recarregue a página e tente de novo.";

    @LocalServerPort
    private int port;

    @Autowired
    private MutableClock clock;

    private ApiClient client;
    private String card;
    private String food;

    @BeforeEach
    void createCard() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
        client = ApiClient.loggedIn(port);
        card = card(client, "Nubank", "5000.00", 25, 5);
        food = categoryId(client, "Alimentação");
    }

    @Test
    void editWithTheCurrentVersionSavesAndIncrementsIt() {
        var created = buy(client, card, "TV", "300", 3, "2026-12-17", food);
        assertThat(created.get("version").asLong()).isZero();
        var path = "/api/purchases/" + created.get("id").asString();

        var response = client.putJson(path, editPurchase(card, "TV", "300", 2, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isEqualTo(1);
        assertThat(read(client.get(path)).get("version").asLong()).isEqualTo(1);
    }

    @Test
    void editWithAnOldVersionAnswersStaleVersionAndKeepsTheInstallments() {
        var path = "/api/purchases/" + buy(client, card, "TV", "300", 3, "2026-12-17", food).get("id").asString();
        var first = client.putJson(path, editPurchase(card, "TV", "300", 2, "2026-12-17", food, 0));

        var second = client.putJson(path, editPurchase(card, "TV velha", "100", 1, "2026-12-10", food, 0));

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(409);
        assertThat(read(second).get("code").asString()).isEqualTo("STALE_VERSION");
        assertThat(read(second).get("detail").asString()).isEqualTo(STALE);
        assertThat(read(client.get(path))).isEqualTo(read(first));
        assertThat(installments(read(client.get(path)))).containsExactly("1 150.00 2027-01", "2 150.00 2027-02");
    }

    @Test
    void editWithoutVersionAnswers400() {
        var created = buy(client, card, "TV", "300", 3, "2026-12-17", food);
        var path = "/api/purchases/" + created.get("id").asString();

        var response = client.putJson(path, purchase(card, "TV", "300", 2, "2026-12-17", food));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(read(response).get("errors").get("version").asString()).isEqualTo(MISSING);
        assertThat(read(client.get(path))).isEqualTo(created);
    }

    @Test
    void anOldVersionIsRefusedBeforeTheOtherChecks() {
        var path = "/api/purchases/" + buy(client, card, "TV", "300", 3, "2026-12-17", food).get("id").asString();
        var archived = card(client, "Antigo", "5000.00", 25, 5);
        archive(client, archived, "Antigo", "5000.00", 25, 5);
        client.putJson(path, editPurchase(card, "TV", "300", 2, "2026-12-17", food, 0));

        var response = client.putJson(path, editPurchase(archived, "TV", "300", 2, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
        assertThat(read(response).get("code").asString()).isEqualTo("STALE_VERSION");
    }

    @Test
    void savingTheSameValuesKeepsTheVersion() {
        var path = "/api/purchases/" + buy(client, card, "TV", "300", 3, "2026-12-17", food).get("id").asString();

        var response = client.putJson(path, editPurchase(card, "TV", "300.0", 3, "2026-12-17", food, 0));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(read(response).get("version").asLong()).isZero();
    }

    /** Each installment as "number amount dueMonth". */
    private static List<String> installments(JsonNode purchase) {
        var list = new ArrayList<String>();
        purchase.get("installments").forEach(i -> list.add(i.get("number").asInt() + " "
                + i.get("amount").asString() + " " + i.get("dueMonth").asString()));
        return list;
    }
}
