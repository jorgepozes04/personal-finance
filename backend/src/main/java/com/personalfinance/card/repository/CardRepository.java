package com.personalfinance.card.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.personalfinance.card.model.CardSummary;
import com.personalfinance.card.model.CreditCard;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface CardRepository extends Repository<CreditCard, UUID> {

    String AVAILABLE_LIMIT_OF_C = "c.limit - coalesce((SELECT sum(n.amount) FROM Installment n"
            + " JOIN n.invoice i WHERE i.cardId = c.id AND i.userId = c.userId AND i.paidOn IS NULL), 0)";

    String AVAILABLE_LIMIT = "SELECT c.id AS cardId, " + AVAILABLE_LIMIT_OF_C
            + " AS amount FROM CreditCard c WHERE c.userId = :userId";

    /** The limit minus the installments in unpaid invoices, computed in the database. It may be negative. */
    interface AvailableLimit {

        UUID getCardId();

        BigDecimal getAmount();
    }

    Optional<CreditCard> findByIdAndUserId(UUID id, UUID userId);

    /** Locks the row, so that edits of the same card apply one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CreditCard> findForUpdateByIdAndUserId(UUID id, UUID userId);

    /** The user's cards with their available limits, in one query, so every card has its limit. */
    @Query("SELECT new com.personalfinance.card.model.CardSummary(c, " + AVAILABLE_LIMIT_OF_C + ")"
            + " FROM CreditCard c WHERE c.userId = :userId")
    List<CardSummary> findSummaries(UUID userId);

    @Query(AVAILABLE_LIMIT + " AND c.id = :id")
    Optional<AvailableLimit> findAvailableLimit(UUID userId, UUID id);

    <S extends CreditCard> S saveAndFlush(S card);

    void delete(CreditCard card);

    void flush();
}
