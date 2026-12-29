package com.personalfinance.recurrence.service;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.category.service.CategoryService;
import com.personalfinance.recurrence.dto.RecurringRuleRequest;
import com.personalfinance.recurrence.dto.UpdateRecurringRuleRequest;
import com.personalfinance.recurrence.model.RecurringRule;
import com.personalfinance.recurrence.repository.RecurringRuleRepository;
import com.personalfinance.recurrence.validation.RecurringRuleMessages;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.exception.StaleVersionException;

@Service
public class RecurringRuleService {

    private final RecurringRuleRepository rules;
    private final OccurrenceService occurrences;
    private final CategoryService categories;

    public RecurringRuleService(RecurringRuleRepository rules, OccurrenceService occurrences,
            CategoryService categories) {
        this.rules = rules;
        this.occurrences = occurrences;
        this.categories = categories;
    }

    /** By day, then description ignoring case. Sorted here because the database does not order accents. */
    @Transactional(readOnly = true)
    public List<RecurringRule> list(UUID userId) {
        var collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(Collator.SECONDARY);
        return rules.findByUserId(userId).stream()
                .sorted(Comparator.comparingInt(RecurringRule::getDayOfMonth)
                        .thenComparing(RecurringRule::getDescription, collator)
                        .thenComparing(RecurringRule::getId))
                .toList();
    }

    @Transactional(readOnly = true)
    public RecurringRule get(UUID userId, UUID id) {
        return rules.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(RecurringRuleMessages.NOT_FOUND));
    }

    /** The rule and its occurrences are saved together or not at all. */
    @Transactional
    public RecurringRule create(UUID userId, RecurringRuleRequest request) {
        var category = categories.requireUsable(userId, request.categoryId(), null);
        var rule = new RecurringRule(userId, category, request.description(), request.amount(), request.dayOfMonth(),
                request.startsOn(), request.endsOn());
        requireValidEnd(rule);
        rules.saveAndFlush(rule);
        occurrences.generateMissing(userId, rule.getId());
        return rule;
    }

    /**
     * Locks the rule first, then its occurrences. All of them change together or not at all. An edit from an older
     * version of the rule changes nothing.
     */
    @Transactional
    public RecurringRule update(UUID userId, UUID id, UpdateRecurringRuleRequest request) {
        var rule = findForUpdate(userId, id);
        StaleVersionException.check(rule.getVersion(), request.version());
        var category = categories.requireUsable(userId, request.categoryId(), rule.getCategory());
        rule.update(category, request.description(), request.amount(), request.dayOfMonth(), request.startsOn(),
                request.endsOn());
        requireValidEnd(rule);
        rules.saveAndFlush(rule);
        occurrences.applyRule(userId, rule);
        return rule;
    }

    /** The occurrences that remain become ordinary transactions: the foreign key clears their rule. */
    @Transactional
    public void delete(UUID userId, UUID id) {
        var rule = findForUpdate(userId, id);
        occurrences.removeOpen(userId, id);
        rules.delete(rule);
    }

    private RecurringRule findForUpdate(UUID userId, UUID id) {
        return rules.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(RecurringRuleMessages.NOT_FOUND));
    }

    private static void requireValidEnd(RecurringRule rule) {
        if (rule.getEndsOn() != null && rule.getEndsOn().isBefore(rule.getStartsOn())) {
            throw new InvalidFieldException("endsOn", RecurringRuleMessages.END_BEFORE_START);
        }
        if (!rule.hasDueDate()) {
            throw new InvalidFieldException("endsOn", RecurringRuleMessages.NO_DUE_DATE);
        }
    }
}
