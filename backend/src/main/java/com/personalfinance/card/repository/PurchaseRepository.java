package com.personalfinance.card.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

import com.personalfinance.card.model.CardPurchase;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface PurchaseRepository extends Repository<CardPurchase, UUID> {

    @EntityGraph(attributePaths = { "category", "installments", "installments.invoice" })
    Optional<CardPurchase> findByIdAndUserId(UUID id, UUID userId);

    /**
     * For every write: serializes writers of the purchase. Loads neither the installments nor their invoices, so the
     * invoices can be locked afterwards and read with their latest values.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CardPurchase> findForUpdateByIdAndUserId(UUID id, UUID userId);

    /** The invoices the purchase has installments in, without loading them. */
    @Query("SELECT DISTINCT n.invoice.id FROM Installment n WHERE n.userId = :userId AND n.purchase.id = :purchaseId")
    List<UUID> findInvoiceIds(UUID userId, UUID purchaseId);

    boolean existsByUserIdAndCardId(UUID userId, UUID cardId);

    <S extends CardPurchase> S saveAndFlush(S purchase);

    void delete(CardPurchase purchase);

    void flush();
}
