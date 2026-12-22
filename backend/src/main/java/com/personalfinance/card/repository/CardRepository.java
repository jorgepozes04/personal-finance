package com.personalfinance.card.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import com.personalfinance.card.model.CreditCard;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface CardRepository extends Repository<CreditCard, UUID> {

    String AVAILABLE_LIMIT = "SELECT c.id AS cardId, c.limit - coalesce((SELECT sum(n.amount) FROM Installment n"
            + " JOIN n.invoice i WHERE i.cardId = c.id AND i.userId = c.userId AND i.paidOn IS NULL), 0)"
            + " AS amount FROM CreditCard c WHERE c.userId = :userId";

    /** The limit minus the installments in unpaid invoices, computed in the database. It may be negative. */
    interface AvailableLimit {

        UUID getCardId();

        BigDecimal getAmount();
    }

    List<CreditCard> findByUserId(UUID userId);

    Optional<CreditCard> findByIdAndUserId(UUID id, UUID userId);

    /** One row per card of the user, in one query. */
    @Query(AVAILABLE_LIMIT)
    List<AvailableLimit> findAvailableLimits(UUID userId);

    @Query(AVAILABLE_LIMIT + " AND c.id = :id")
    Optional<AvailableLimit> findAvailableLimit(UUID userId, UUID id);

    <S extends CreditCard> S saveAndFlush(S card);

    void delete(CreditCard card);

    void flush();
}
