package com.personalfinance.transaction.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

import com.personalfinance.transaction.model.Transaction;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface TransactionRepository extends Repository<Transaction, UUID> {

    @EntityGraph(attributePaths = "category")
    List<Transaction> findByUserIdAndDueOnBetweenOrderByDueOnAscCreatedAtAscIdAsc(UUID userId, LocalDate from,
            LocalDate to);

    @EntityGraph(attributePaths = "category")
    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

    /**
     * For every write: serializes writers of the same row, so a stale copy never overwrites another request's
     * change. No fetch join, so the category row is not locked.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Transaction> findForUpdateByIdAndUserId(UUID id, UUID userId);

    /**
     * The rule of an occurrence, to lock it before the occurrence. Reads only the id, so no entity is loaded before
     * the wait. Empty if the transaction has no rule or does not exist.
     */
    @Query("SELECT t.ruleId FROM Transaction t WHERE t.id = :id AND t.userId = :userId")
    Optional<UUID> findRuleId(UUID id, UUID userId);

    /** The months, as their first day, in which the rule already has an occurrence. */
    @Query("SELECT t.referenceMonth FROM Transaction t WHERE t.userId = :userId AND t.ruleId = :ruleId"
            + " AND t.referenceMonth >= :fromMonth")
    Set<LocalDate> findReferenceMonths(UUID userId, UUID ruleId, LocalDate fromMonth);

    /**
     * The occurrences that follow an edit of the rule: pending and not adjusted. The conditions are here, not in Java,
     * so PostgreSQL checks them again after waiting for a lock. Locked in the order of the months.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.userId = :userId AND t.ruleId = :ruleId"
            + " AND t.referenceMonth >= :fromMonth AND t.status = PENDING AND t.adjusted = false"
            + " ORDER BY t.referenceMonth")
    List<Transaction> findReplaceableForUpdate(UUID userId, UUID ruleId, LocalDate fromMonth);

    /** The occurrences that go away with the rule: pending or skipped, adjusted or not. Locked in the same way. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.userId = :userId AND t.ruleId = :ruleId"
            + " AND t.referenceMonth >= :fromMonth AND t.status IN (PENDING, SKIPPED) ORDER BY t.referenceMonth")
    List<Transaction> findRemovableForUpdate(UUID userId, UUID ruleId, LocalDate fromMonth);

    <S extends Transaction> S saveAndFlush(S transaction);

    <S extends Transaction> List<S> saveAll(Iterable<S> transactions);

    void delete(Transaction transaction);

    void deleteAll(Iterable<? extends Transaction> transactions);

    void flush();
}
