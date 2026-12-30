package com.personalfinance.recurrence;

import static com.personalfinance.RowLock.awaitWaiters;
import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.edit;
import static com.personalfinance.recurrence.RecurrenceTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.RowLock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.recurrence.service.OccurrenceService;

/** A test connection holds a row while the code under test waits for it, then commits a change to that row. */
@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class RecurringRuleConcurrencyIT {

    private static final String SETTLE = "UPDATE transactions SET status = 'SETTLED', settled_on = DATE '2026-12-20'"
            + " WHERE id = ?::uuid";

    @LocalServerPort
    private int port;

    @Autowired
    private OccurrenceService occurrences;

    @Autowired
    private MutableClock clock;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ApiClient client;
    private UUID userId;
    private String category;
    private UUID ruleId;

    @BeforeEach
    void createRule() throws Exception {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
        client = ApiClient.loggedIn(port);
        userId = userId(client);
        category = categoryId(client, "Moradia");
        ruleId = RecurrenceTestSupport.create(client, "Aluguel", 10, category, "2026-12-01", null);
    }

    @Test
    void anOccurrenceSettledWhileTheRuleIsEditedKeepsTheAmountThatWasPaid() throws Exception {
        try (var executor = Executors.newCachedThreadPool();
                var lock = new RowLock(dataSource, "transactions", marchId())) {
            var update = executor.submit(() -> client.putJson(RULES + "/" + ruleId,
                    edit("Aluguel", "20", 10, category, "2026-12-01", null, 0)));
            awaitWaiters(jdbcTemplate, "transactions", 1);
            lock.execute(SETTLE);
            lock.commit();

            assertThat(update.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        }

        assertThat(transactions()).hasSize(12)
                .contains("2027-02-10|20.00|PENDING", "2027-03-10|10.00|SETTLED|2026-12-20", "2027-04-10|20.00|PENDING");
    }

    @Test
    void anOccurrenceSettledWhileTheRuleIsDeletedRemains() throws Exception {
        try (var executor = Executors.newCachedThreadPool();
                var lock = new RowLock(dataSource, "transactions", marchId())) {
            var delete = executor.submit(() -> client.delete(RULES + "/" + ruleId));
            awaitWaiters(jdbcTemplate, "transactions", 1);
            lock.execute(SETTLE);
            lock.commit();

            assertThat(delete.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(204);
        }

        assertThat(transactions()).containsExactly("2027-03-10|10.00|SETTLED|2026-12-20");
    }

    @Test
    void aMonthGeneratedAfterWaitingForAnEditHasTheNewAmount() throws Exception {
        clock.set(LocalDateTime.of(2027, 1, 1, 0, 5));
        try (var executor = Executors.newCachedThreadPool();
                var lock = new RowLock(dataSource, "recurring_rules", ruleId.toString())) {
            var generation = executor.submit(() -> occurrences.generateMissing(userId, ruleId));
            awaitWaiters(jdbcTemplate, "recurring_rules", 1);
            lock.execute("UPDATE recurring_rules SET amount = 20 WHERE id = ?::uuid");
            lock.commit();

            generation.get(15, TimeUnit.SECONDS);
        }

        assertThat(transactions()).hasSize(13).contains("2027-11-10|10.00|PENDING").endsWith("2027-12-10|20.00|PENDING");
    }

    @Test
    void generatingAfterWaitingForADeletionCreatesNothing() throws Exception {
        clock.set(LocalDateTime.of(2027, 1, 1, 0, 5));
        var before = transactions();
        try (var executor = Executors.newCachedThreadPool();
                var lock = new RowLock(dataSource, "recurring_rules", ruleId.toString())) {
            var generation = executor.submit(() -> occurrences.generateMissing(userId, ruleId));
            awaitWaiters(jdbcTemplate, "recurring_rules", 1);
            lock.execute("DELETE FROM recurring_rules WHERE id = ?::uuid");
            lock.commit();

            generation.get(15, TimeUnit.SECONDS);
        }

        assertThat(transactions()).hasSize(12).isEqualTo(before);
    }

    @Test
    void aMonthReactivatedAfterWaitingForAnEditHasTheNewAmount() throws Exception {
        reactivateMarchWhileTheRuleChanges("UPDATE recurring_rules SET amount = 20 WHERE id = ?::uuid");

        assertThat(transactions()).hasSize(12).contains("2027-03-10|20.00|PENDING");
        assertThat(marchIsAdjusted()).isFalse();
    }

    @Test
    void aMonthReactivatedAfterWaitingForADeletionKeepsItsValues() throws Exception {
        reactivateMarchWhileTheRuleChanges("DELETE FROM recurring_rules WHERE id = ?::uuid");

        assertThat(transactions()).hasSize(12).contains("2027-03-10|10.00|PENDING");
        assertThat(marchIsAdjusted()).isFalse();
    }

    @Test
    void anAdjustmentSavedWhileTheReactivationWaitsIsKept() throws Exception {
        reactivateMarchWhileTheRuleChanges("UPDATE transactions SET amount = 99, adjusted = true"
                + " WHERE rule_id = ?::uuid AND reference_month = DATE '2027-03-01'");

        assertThat(transactions()).hasSize(12).contains("2027-03-10|99.00|PENDING");
        assertThat(marchIsAdjusted()).isTrue();
    }

    /** {@code change} runs while the reactivation waits for the rule, whose id is its only parameter. */
    private void reactivateMarchWhileTheRuleChanges(String change) throws Exception {
        var skip = "/api/transactions/" + marchId() + "/skip";
        assertThat(client.putJson(skip, "").statusCode()).isEqualTo(200);
        try (var executor = Executors.newCachedThreadPool();
                var lock = new RowLock(dataSource, "recurring_rules", ruleId.toString())) {
            var reactivation = executor.submit(() -> client.delete(skip));
            awaitWaiters(jdbcTemplate, "recurring_rules", 1);
            lock.execute(change);
            lock.commit();

            assertThat(reactivation.get(15, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        }
    }

    private boolean marchIsAdjusted() {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT adjusted FROM transactions WHERE user_id = ?"
                + " AND reference_month = DATE '2027-03-01'", Boolean.class, userId));
    }

    private String marchId() {
        return jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE rule_id = ?"
                + " AND reference_month = DATE '2027-03-01'", UUID.class, ruleId).toString();
    }

    /** Every transaction of the user by due date: due date, amount, status and settlement date if any. */
    private List<String> transactions() {
        return jdbcTemplate.queryForList("SELECT concat_ws('|', due_on, amount, status, settled_on) FROM transactions"
                + " WHERE user_id = ? ORDER BY due_on", String.class, userId);
    }
}
