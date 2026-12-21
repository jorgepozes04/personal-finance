package com.personalfinance.recurrence.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.recurrence.model.RecurringRule;
import com.personalfinance.recurrence.repository.RecurringRuleRepository;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.transaction.model.Transaction;
import com.personalfinance.transaction.model.TransactionStatus;
import com.personalfinance.transaction.repository.TransactionRepository;
import com.personalfinance.transaction.validation.TransactionMessages;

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

    /**
     * Applies an edited rule from the current month on: updates the pending occurrences that were not adjusted, removes
     * those now outside its start and end, and creates the missing ones. The caller must hold the lock on the rule.
     */
    @Transactional
    public void applyRule(UUID userId, RecurringRule rule) {
        for (var occurrence : transactions.findReplaceableForUpdate(userId, rule.getId(), currentMonth())) {
            rule.dueOn(occurrence.getReferenceMonth()).ifPresentOrElse(
                    dueOn -> occurrence.followRule(rule.getCategory(), rule.getDescription(), rule.getAmount(), dueOn),
                    () -> transactions.delete(occurrence));
        }
        generateMissing(userId, rule.getId());
    }

    /**
     * Removes the pending and skipped occurrences from the current month on, before their rule is deleted. The caller
     * must hold the lock on the rule.
     */
    @Transactional
    public void removeOpen(UUID userId, UUID ruleId) {
        transactions.deleteAll(transactions.findRemovableForUpdate(userId, ruleId, currentMonth()));
        transactions.flush();
    }

    /**
     * Makes a skipped transaction pending again. From the current month on, an occurrence that was not adjusted takes
     * the current values of its rule. Outside the rule's start and end it keeps its own and becomes adjusted, or the
     * next edit of the rule would delete it. Locks the rule first, then the occurrence, like the edits of a rule.
     */
    @Transactional
    public Transaction reactivate(UUID userId, UUID id) {
        var rule = transactions.findRuleId(id, userId)
                .flatMap(ruleId -> rules.findForUpdateByIdAndUserId(ruleId, userId));
        var transaction = transactions.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(TransactionMessages.NOT_FOUND));
        if (transaction.getStatus() == TransactionStatus.SKIPPED) {
            transaction.unskip();
            if (rule.isPresent() && !transaction.isAdjusted()
                    && !transaction.getReferenceMonth().isBefore(YearMonth.now(clock))) {
                followRuleOrKeep(transaction, rule.get());
            }
        }
        // For the response, which is built after the session. The lock query does not load it.
        Hibernate.initialize(transaction.getCategory());
        return transactions.saveAndFlush(transaction);
    }

    private static void followRuleOrKeep(Transaction occurrence, RecurringRule rule) {
        rule.dueOn(occurrence.getReferenceMonth()).ifPresentOrElse(
                dueOn -> occurrence.followRule(rule.getCategory(), rule.getDescription(), rule.getAmount(), dueOn),
                occurrence::markAdjusted);
    }

    private LocalDate currentMonth() {
        return YearMonth.now(clock).atDay(1);
    }
}
