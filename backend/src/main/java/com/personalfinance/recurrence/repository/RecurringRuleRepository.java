package com.personalfinance.recurrence.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

import com.personalfinance.recurrence.model.RecurringRule;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface RecurringRuleRepository extends Repository<RecurringRule, UUID> {

    record RuleKey(UUID id, UUID userId) {
    }

    @EntityGraph(attributePaths = "category")
    List<RecurringRule> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "category")
    Optional<RecurringRule> findByIdAndUserId(UUID id, UUID userId);

    /** Serializes whatever changes the rule or its occurrences. No fetch join, so the category is not locked. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RecurringRule> findForUpdateByIdAndUserId(UUID id, UUID userId);

    /** The rules of every user that did not end before the month. Only for the job, which has no session. */
    @Query("SELECT r.id, r.userId FROM RecurringRule r WHERE r.endsOn IS NULL OR r.endsOn >= :firstOfMonth")
    List<RuleKey> findOpenRuleKeys(LocalDate firstOfMonth);

    <S extends RecurringRule> S saveAndFlush(S rule);

    void delete(RecurringRule rule);
}
