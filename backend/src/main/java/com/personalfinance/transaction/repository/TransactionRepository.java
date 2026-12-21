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

    /** The months, as their first day, in which the rule already has an occurrence. */
    @Query("SELECT t.referenceMonth FROM Transaction t WHERE t.userId = :userId AND t.ruleId = :ruleId"
            + " AND t.referenceMonth >= :fromMonth")
    Set<LocalDate> findReferenceMonths(UUID userId, UUID ruleId, LocalDate fromMonth);

    <S extends Transaction> S saveAndFlush(S transaction);

    <S extends Transaction> List<S> saveAll(Iterable<S> transactions);

    void delete(Transaction transaction);
}
