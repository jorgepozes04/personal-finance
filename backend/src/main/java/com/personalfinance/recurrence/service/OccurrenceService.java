package com.personalfinance.recurrence.service;

import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.recurrence.repository.RecurringRuleRepository;
import com.personalfinance.transaction.model.Transaction;
import com.personalfinance.transaction.repository.TransactionRepository;

@Service
public class OccurrenceService {

    /** The current month and the next eleven. */
    private static final int MONTHS = 12;

    private final RecurringRuleRepository rules;
    private final TransactionRepository transactions;
    private final Clock clock;

    public OccurrenceService(RecurringRuleRepository rules, TransactionRepository transactions, Clock clock) {
        this.rules = rules;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Creates the occurrences that do not exist yet. The lock on the rule makes simultaneous calls wait for each
     * other, so the second one sees what the first created. Does nothing if the rule is gone.
     */
    @Transactional
    public void generateMissing(UUID userId, UUID ruleId) {
        var found = rules.findForUpdateByIdAndUserId(ruleId, userId);
        if (found.isEmpty()) {
            return;
        }
        var rule = found.get();
        var firstMonth = YearMonth.now(clock);
        var existing = transactions.findReferenceMonths(userId, ruleId, firstMonth.atDay(1));
        var missing = new ArrayList<Transaction>();
        for (var i = 0; i < MONTHS; i++) {
            var month = firstMonth.plusMonths(i);
            if (!existing.contains(month.atDay(1))) {
                rule.dueOn(month).ifPresent(dueOn -> missing.add(Transaction.occurrence(userId, ruleId, month,
                        rule.getCategory(), rule.getDescription(), rule.getAmount(), dueOn)));
            }
        }
        transactions.saveAll(missing);
    }
}
