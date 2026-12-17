package com.personalfinance.transaction;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface TransactionRepository extends Repository<Transaction, UUID> {

    @EntityGraph(attributePaths = "category")
    List<Transaction> findByUserIdAndDueOnBetweenOrderByDueOnAscCreatedAtAscIdAsc(UUID userId, LocalDate from,
            LocalDate to);

    @EntityGraph(attributePaths = "category")
    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

    <S extends Transaction> S saveAndFlush(S transaction);

    void delete(Transaction transaction);
}
