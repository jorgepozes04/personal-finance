package com.personalfinance.recurrence;

import static com.personalfinance.transaction.TransactionTestSupport.JSON;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;

/** Helpers shared by the recurring rule integration tests. */
public final class RecurrenceTestSupport {

    public static final String RULES = "/api/recurring-rules";

    private RecurrenceTestSupport() {
    }

    public static String body(String description, String amount, int dayOfMonth, String categoryId, String startsOn,
            String endsOn) {
        return "{\"description\":" + JSON.writeValueAsString(description) + ",\"amount\":\"" + amount
                + "\",\"dayOfMonth\":" + dayOfMonth + ",\"categoryId\":\"" + categoryId + "\",\"startsOn\":\"" + startsOn
                + "\",\"endsOn\":" + (endsOn == null ? "null" : "\"" + endsOn + "\"") + "}";
    }

    /** The body of an edit made from the given version of the rule. */
    public static String edit(String description, String amount, int dayOfMonth, String categoryId, String startsOn,
            String endsOn, long version) {
        return body(description, amount, dayOfMonth, categoryId, startsOn, endsOn)
                .replaceFirst("}$", ",\"version\":" + version + "}");
    }

    /** The current version of the rule, as a form that loads it now would send. */
    public static long version(ApiClient client, Object ruleId) {
        return JSON.readTree(client.get(RULES + "/" + ruleId).body()).get("version").asLong();
    }

    /** Creates a rule and returns its id. */
    public static UUID create(ApiClient client, String description, int dayOfMonth, String categoryId, String startsOn,
            String endsOn) throws Exception {
        var response = client.postJson(RULES, body(description, "10", dayOfMonth, categoryId, startsOn, endsOn));
        if (response.statusCode() != 201) {
            throw new AssertionError(response.statusCode() + " " + response.body());
        }
        return UUID.fromString(JSON.readTree(response.body()).get("id").asString());
    }

    /** The due dates of the rule's occurrences, as text and in order. */
    public static List<String> dueDates(JdbcTemplate jdbcTemplate, UUID ruleId) {
        return jdbcTemplate.queryForList("SELECT due_on::text FROM transactions WHERE rule_id = ? ORDER BY due_on",
                String.class, ruleId);
    }

    public static UUID userId(ApiClient client) throws Exception {
        return UUID.fromString(JSON.readTree(client.get("/api/auth/me").body()).get("id").asString());
    }
}
