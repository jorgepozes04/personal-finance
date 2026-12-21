package com.personalfinance.recurrence;

import static com.personalfinance.recurrence.RecurrenceTestSupport.RULES;
import static com.personalfinance.recurrence.RecurrenceTestSupport.body;
import static com.personalfinance.recurrence.RecurrenceTestSupport.create;
import static com.personalfinance.recurrence.RecurrenceTestSupport.dueDates;
import static com.personalfinance.recurrence.RecurrenceTestSupport.userId;
import static com.personalfinance.transaction.TransactionTestSupport.categoryId;
import static com.personalfinance.transaction.TransactionTestSupport.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.personalfinance.ApiClient;
import com.personalfinance.MutableClock;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.recurrence.service.OccurrenceJob;
import com.personalfinance.recurrence.service.OccurrenceService;
import com.personalfinance.transaction.TransactionTestSupport;

@Import({ TestcontainersConfiguration.class, MutableClock.Configuration.class })
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties =
        "logging.level.org.apache.catalina.core.ContainerBase=OFF") // Tomcat logs the injected failure
@ExtendWith(OutputCaptureExtension.class)
class OccurrenceJobIT {

    @LocalServerPort
    private int port;

    @Autowired
    private OccurrenceJob job;

    @MockitoSpyBean
    private OccurrenceService occurrences;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private List<ScheduledTaskHolder> scheduledTaskHolders;

    @Autowired
    private ConfigurableApplicationContext context;

    @BeforeEach
    void resetClock() {
        clock.set(LocalDateTime.of(2026, 12, 21, 12, 0));
    }

    @Test
    void addsOnlyTheMonthThatIsMissing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-12-01", null);
        var created = dueDates(jdbcTemplate, ruleId);

        job.run();

        assertThat(created).hasSize(12);
        assertThat(dueDates(jdbcTemplate, ruleId)).isEqualTo(created);

        clock.set(LocalDateTime.of(2027, 1, 1, 0, 5));
        job.run();
        job.run();

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(13).containsAll(created).endsWith("2027-12-05");
    }

    @Test
    void aFutureRuleGetsItsFirstOccurrenceWhenItsStartIsWithinTwelveMonths() throws Exception {
        var client = ApiClient.loggedIn(port);
        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2028-06-01", null);

        clock.set(LocalDateTime.of(2027, 6, 30, 12, 0));
        job.run();

        assertThat(dueDates(jdbcTemplate, ruleId)).isEmpty();

        clock.set(LocalDateTime.of(2027, 7, 1, 0, 5));
        job.run();

        assertThat(dueDates(jdbcTemplate, ruleId)).containsExactly("2028-06-05");
    }

    @Test
    void aRuleThatEndedGetsNothing() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var ended = create(client, "Antiga", 5, category, "2026-01-01", "2026-06-30");
        var ending = create(client, "Curso", 5, category, "2026-12-01", "2027-02-10");

        clock.set(LocalDateTime.of(2027, 2, 1, 0, 5));
        job.run();

        assertThat(dueDates(jdbcTemplate, ended)).isEmpty();
        assertThat(dueDates(jdbcTemplate, ending)).containsExactly("2026-12-05", "2027-01-05", "2027-02-05");
    }

    @Test
    void aRuleKeepsWorkingAfterItsCategoryIsArchived() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var ruleId = create(client, "Aluguel", 5, category, "2026-12-01", null);
        var archived = client.putJson("/api/categories/" + category,
                "{\"name\":\"Moradia\",\"color\":\"#112233\",\"archived\":true}");
        assertThat(archived.statusCode()).isEqualTo(200);

        clock.set(LocalDateTime.of(2027, 1, 1, 0, 5));
        job.run();

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(13).endsWith("2027-12-05");
    }

    /** Both calls are held at the lock of the rule, so they really overlap. */
    @Test
    void simultaneousCallsCreateEachMonthOnce() throws Exception {
        var client = ApiClient.loggedIn(port);
        var userId = userId(client);
        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-12-01", null);
        clock.set(LocalDateTime.of(2027, 3, 1, 12, 0));

        try (var executor = Executors.newFixedThreadPool(2); var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT 1 FROM recurring_rules WHERE id = ? FOR UPDATE")) {
                lock.setObject(1, ruleId);
                lock.execute();
            }
            var first = executor.submit(() -> occurrences.generateMissing(userId, ruleId));
            var second = executor.submit(() -> occurrences.generateMissing(userId, ruleId));
            try {
                awaitTwoWaiters();
            } finally {
                connection.rollback();
            }

            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(15).doesNotHaveDuplicates().endsWith("2028-02-05");
    }

    @Test
    void aFailingRuleDoesNotStopTheOthersAndIsLoggedWithoutItsData(CapturedOutput output) throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var before = create(client, "Luz", 5, category, "2026-12-01", null);
        var failing = create(client, "Terapia", 5, category, "2026-12-01", null);
        var after = create(client, "Internet", 5, category, "2026-12-01", null);
        doThrow(new IllegalStateException("Failing row contains (Terapia, 987.65)")).when(occurrences)
                .generateMissing(any(), eq(failing));

        clock.set(LocalDateTime.of(2027, 1, 1, 0, 5));
        job.run();

        assertThat(dueDates(jdbcTemplate, before)).hasSize(13);
        assertThat(dueDates(jdbcTemplate, failing)).hasSize(12);
        assertThat(dueDates(jdbcTemplate, after)).hasSize(13);
        assertThat(output).contains(failing.toString(), "IllegalStateException").doesNotContain("Terapia", "987.65");
    }

    @Test
    void aFailureCreatingTheOccurrencesLeavesNoRule() throws Exception {
        var client = ApiClient.loggedIn(port);
        doThrow(new IllegalStateException("injected")).when(occurrences).generateMissing(any(), any());

        var response = client.postJson(RULES,
                body("Aluguel", "10", 5, categoryId(client, "Moradia"), "2026-12-01", null));

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(read(client.get(RULES))).isEmpty();
    }

    @Test
    void aSkippedMonthAndAnAdjustedOneAreNotCreatedAgain() throws Exception {
        var client = ApiClient.loggedIn(port);
        var category = categoryId(client, "Moradia");
        var ruleId = create(client, "Aluguel", 5, category, "2026-12-01", null);
        var march = occurrenceId(ruleId, "2027-03-01");
        var april = occurrenceId(ruleId, "2027-04-01");
        assertThat(client.putJson("/api/transactions/" + march + "/skip", "").statusCode()).isEqualTo(200);
        assertThat(client.putJson("/api/transactions/" + april,
                TransactionTestSupport.body("Aluguel", "\"10\"", "2027-05-05", category)).statusCode()).isEqualTo(200);
        var before = dueDates(jdbcTemplate, ruleId);

        clock.set(LocalDateTime.of(2027, 3, 1, 0, 5));
        job.run();
        job.run();

        assertThat(jdbcTemplate.queryForList("SELECT reference_month::text FROM transactions WHERE rule_id = ?"
                + " AND reference_month IN (DATE '2027-03-01', DATE '2027-04-01') ORDER BY 1", String.class,
                ruleId)).containsExactly("2027-03-01", "2027-04-01");
        assertThat(dueDates(jdbcTemplate, ruleId)).containsAll(before).hasSize(before.size() + 3)
                .endsWith("2028-02-05");
    }

    private UUID occurrenceId(UUID ruleId, String referenceMonth) {
        return jdbcTemplate.queryForObject("SELECT id FROM transactions WHERE rule_id = ? AND reference_month = ?::date",
                UUID.class, ruleId, referenceMonth);
    }

    @Test
    void runsWhenTheApplicationStarts() throws Exception {
        var client = ApiClient.loggedIn(port);
        var ruleId = create(client, "Aluguel", 5, categoryId(client, "Moradia"), "2026-12-01", null);
        clock.set(LocalDateTime.of(2027, 1, 1, 12, 0));

        context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], context, Duration.ZERO));

        assertThat(dueDates(jdbcTemplate, ruleId)).hasSize(13);
    }

    @Test
    void isScheduledDaily() {
        assertThat(scheduledTaskHolders).flatExtracting(ScheduledTaskHolder::getScheduledTasks)
                .extracting(ScheduledTask::getTask)
                .filteredOn(CronTask.class::isInstance)
                .extracting(task -> ((CronTask) task).getExpression())
                .containsExactly("0 5 0 * * *");
    }

    private void awaitTwoWaiters() throws InterruptedException {
        var deadline = System.nanoTime() + 15_000_000_000L;
        while (System.nanoTime() < deadline) {
            var waiting = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                    + " AND datname = current_database() AND query ILIKE '%recurring_rules%'", Integer.class);
            if (waiting != null && waiting == 2) {
                return;
            }
            Thread.sleep(25); // polling the database, not synchronizing
        }
        throw new AssertionError("The two calls are not waiting for the rule: generateMissing does not lock it");
    }
}
