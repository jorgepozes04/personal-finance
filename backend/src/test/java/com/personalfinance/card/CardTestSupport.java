package com.personalfinance.card;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;

/** Helpers shared by the integration tests of cards, purchases and invoices. */
final class CardTestSupport {

    private CardTestSupport() {
    }

    static String card(ApiClient client, String name, String limit, int closingDay, int dueDay) {
        var response = client.postJson("/api/cards", JSON.writeValueAsString(
                Map.of("name", name, "limit", limit, "closingDay", closingDay, "dueDay", dueDay)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return read(response).get("id").asString();
    }

    /** Edits from the current version of the card. */
    static void archive(ApiClient client, String cardId, String name, String limit, int closingDay, int dueDay) {
        var version = read(client.get("/api/cards/" + cardId)).get("version").asLong();
        var response = client.putJson("/api/cards/" + cardId, JSON.writeValueAsString(Map.of("name", name, "limit",
                limit, "closingDay", closingDay, "dueDay", dueDay, "archived", true, "version", version)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    static String purchase(String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId) {
        return JSON.writeValueAsString(Map.of("cardId", cardId, "description", description, "amount", amount,
                "installmentCount", installmentCount, "purchasedOn", purchasedOn, "categoryId", categoryId));
    }

    /** The body of an edit made from the given version of the purchase. */
    static String editPurchase(String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId, long version) {
        return purchase(cardId, description, amount, installmentCount, purchasedOn, categoryId)
                .replaceFirst("}$", ",\"version\":" + version + "}");
    }

    /** Creates the purchase and answers its JSON. */
    static JsonNode buy(ApiClient client, String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId) {
        var response = client.postJson("/api/purchases",
                purchase(cardId, description, amount, installmentCount, purchasedOn, categoryId));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return read(response);
    }

    static String payment(String paidOn) {
        return "{\"paidOn\":" + (paidOn == null ? "null" : "\"" + paidOn + "\"") + "}";
    }

    static UUID userId(ApiClient client) {
        return UUID.fromString(read(client.get("/api/auth/me")).get("id").asString());
    }

    static JsonNode read(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    static void assertError(HttpResponse<String> response, String field, String message) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        var errors = read(response).get("errors");
        assertThat(errors).as(response.body()).isNotNull();
        assertThat(errors.get(field)).as(response.body()).isNotNull();
        assertThat(errors.get(field).asString()).isEqualTo(message);
    }

    static void assertDetail(HttpResponse<String> response, int status, String detail) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(read(response).get("detail").asString()).isEqualTo(detail);
    }
}
