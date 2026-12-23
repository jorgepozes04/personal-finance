package com.personalfinance.dashboard;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import com.personalfinance.ApiClient;

/** Helpers shared by the integration tests of the dashboard. */
final class DashboardTestSupport {

    private DashboardTestSupport() {
    }

    static String card(ApiClient client, String name, String limit, int closingDay, int dueDay) {
        var response = client.postJson("/api/cards", JSON.writeValueAsString(
                Map.of("name", name, "limit", limit, "closingDay", closingDay, "dueDay", dueDay)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JSON.readTree(response.body()).get("id").asString();
    }

    /** Creates the purchase and answers its JSON. */
    static JsonNode buy(ApiClient client, String cardId, String description, String amount, int installmentCount,
            String purchasedOn, String categoryId) {
        var response = client.postJson("/api/purchases", JSON.writeValueAsString(Map.of("cardId", cardId,
                "description", description, "amount", amount, "installmentCount", installmentCount, "purchasedOn",
                purchasedOn, "categoryId", categoryId)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return JSON.readTree(response.body());
    }

    static String payment(String paidOn) {
        return "{\"paidOn\":\"" + paidOn + "\"}";
    }

    /** The id of the invoice that the purchase's n-th installment (from 0) landed in. */
    static String invoiceOf(JsonNode purchase, int installment) {
        return purchase.get("installments").get(installment).get("invoiceId").asString();
    }

    static void pay(ApiClient client, String invoiceId, String paidOn) {
        var response = client.putJson("/api/invoices/" + invoiceId + "/payment", payment(paidOn));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    static UUID userId(ApiClient client) {
        return UUID.fromString(JSON.readTree(client.get("/api/auth/me").body()).get("id").asString());
    }

    static JsonNode summary(ApiClient client, String month) {
        var response = client.get("/api/dashboard/summary?month=" + month);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    static JsonNode evolution(ApiClient client, String month) {
        var response = client.get("/api/dashboard/evolution?month=" + month);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    static JsonNode categories(ApiClient client, String month) {
        var response = client.get("/api/dashboard/categories?month=" + month);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    /** {@code "income/expense/result"} of one month of the evolution, as the API sends them. */
    static String figures(JsonNode evolution, String month) {
        for (var entry : evolution) {
            if (entry.get("month").asString().equals(month)) {
                return entry.get("income").asString() + "/" + entry.get("expense").asString() + "/"
                        + entry.get("result").asString();
            }
        }
        throw new AssertionError("No month " + month);
    }

    static JsonNode agenda(ApiClient client) {
        var response = client.get("/api/dashboard/agenda");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    /** {@code "expected/realized"} of one of the summary's totals, as the API sends them. */
    static String totals(JsonNode summary, String field) {
        return summary.get(field).get("expected").asString() + "/" + summary.get(field).get("realized").asString();
    }
}
