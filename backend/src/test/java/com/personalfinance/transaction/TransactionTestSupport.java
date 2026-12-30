package com.personalfinance.transaction;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;

/** Helpers shared by the integration tests that use transactions. */
public final class TransactionTestSupport {

    public static final ObjectMapper JSON = new ObjectMapper();
    public static final ZoneId BRAZIL = ZoneId.of("America/Sao_Paulo");

    private TransactionTestSupport() {
    }

    public static LocalDate today() {
        return LocalDate.now(BRAZIL);
    }

    public static String categoryId(ApiClient client, String name) throws Exception {
        for (var category : JSON.readTree(client.get("/api/categories").body())) {
            if (category.get("name").asString().equals(name)) {
                return category.get("id").asString();
            }
        }
        throw new AssertionError("No category " + name);
    }

    /** {@code amountJson} is raw JSON, so tests can send a string, a number or null. */
    public static String body(String description, String amountJson, String dueOn, String categoryId) {
        return "{\"description\":" + JSON.writeValueAsString(description) + ",\"amount\":" + amountJson
                + ",\"dueOn\":\"" + dueOn + "\",\"categoryId\":\"" + categoryId + "\"}";
    }

    public static String body(String description, String amount, String dueOn, String categoryId, String settledOn) {
        return body(description, "\"" + amount + "\"", dueOn, categoryId).replaceFirst("}$",
                ",\"settledOn\":" + (settledOn == null ? "null" : "\"" + settledOn + "\"") + "}");
    }

    /** The body of an edit made from the given version of the transaction. */
    public static String edit(String description, String amountJson, String dueOn, String categoryId, long version) {
        return body(description, amountJson, dueOn, categoryId).replaceFirst("}$", ",\"version\":" + version + "}");
    }

    /** The current version of the transaction, as a form that loads it now would send. */
    public static long version(ApiClient client, Object id) {
        return JSON.readTree(client.get("/api/transactions/" + id).body()).get("version").asLong();
    }

    public static JsonNode create(ApiClient client, String description, String amount, String dueOn, String categoryId)
            throws Exception {
        var response = client.postJson("/api/transactions", body(description, "\"" + amount + "\"", dueOn, categoryId));
        if (response.statusCode() != 201) {
            throw new AssertionError(response.statusCode() + " " + response.body());
        }
        return JSON.readTree(response.body());
    }

    public static JsonNode read(HttpResponse<String> response) throws Exception {
        return JSON.readTree(response.body());
    }

    public static JsonNode get(ApiClient client, String id) throws Exception {
        var response = client.get("/api/transactions/" + id);
        if (response.statusCode() != 200) {
            throw new AssertionError(response.statusCode() + " " + response.body());
        }
        return JSON.readTree(response.body());
    }
}
