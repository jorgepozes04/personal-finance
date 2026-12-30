package com.personalfinance.recurrence.service;

import java.time.Clock;
import java.time.YearMonth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.personalfinance.recurrence.repository.RecurringRuleRepository;
import com.personalfinance.shared.database.DatabaseErrors;

/** Keeps the next twelve months of every rule filled. Each rule has its own transaction. */
@Component
public class OccurrenceJob {

    private static final Logger log = LoggerFactory.getLogger(OccurrenceJob.class);

    private final RecurringRuleRepository rules;
    private final OccurrenceService occurrences;
    private final Clock clock;

    public OccurrenceJob(RecurringRuleRepository rules, OccurrenceService occurrences, Clock clock) {
        this.rules = rules;
        this.occurrences = occurrences;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * *", zone = "${app.time-zone}")
    public void run() {
        for (var key : rules.findOpenRuleKeys(YearMonth.now(clock).atDay(1))) {
            try {
                occurrences.generateMissing(key.userId(), key.id());
            } catch (RuntimeException e) {
                // Never the message: a database message may quote the row, with its description and amount.
                log.error("Could not generate the occurrences of rule {}: {}", key.id(), DatabaseErrors.describe(e));
            }
        }
    }
}
