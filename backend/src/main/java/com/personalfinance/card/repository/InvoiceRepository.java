package com.personalfinance.card.repository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;
import com.personalfinance.card.model.Invoice;

/**
 * Not a JpaRepository: owned tables must never be read by id alone (ADR 0004).
 *
 * <p>The lock on invoice rows serializes everything that changes an invoice: purchases that land in it or leave it,
 * and payments. Rows are always locked in due-month order, in one statement, so two requests never wait for each
 * other in a cycle. Lock before loading any {@link Invoice} in the transaction: a locking query returns an entity that
 * is already loaded as it is, without the values that were committed while it waited.
 */
public interface InvoiceRepository extends Repository<Invoice, UUID> {

    /** How many times an invoice that disappears between the insert and the lock is inserted again. */
    int LOCK_ATTEMPTS = 3;

    /** The invoices of the plan, by due month, locked. Creates those that are missing. */
    default Map<YearMonth, Invoice> lockForPurchase(UUID userId, UUID cardId, List<PlannedInstallment> plan) {
        return lockForPurchase(userId, cardId, plan, List.of());
    }

    /**
     * As {@link #lockForPurchase(UUID, UUID, List)}, and also locks {@code otherInvoiceIds} in the same statement and
     * order: editing a purchase locks the invoices it leaves together with those it goes to. Only the invoices of the
     * plan are returned. Missing invoices are inserted with {@code ON CONFLICT DO NOTHING}, so concurrent purchases
     * share one; one that an empty-invoice removal deletes before the lock is inserted again.
     */
    default Map<YearMonth, Invoice> lockForPurchase(UUID userId, UUID cardId, List<PlannedInstallment> plan,
            Collection<UUID> otherInvoiceIds) {
        var dueMonths = plan.stream().map(p -> p.dueMonth().atDay(1)).toList();
        for (var attempt = 1; ; attempt++) {
            for (var planned : plan) {
                insertIfMissing(userId, cardId, planned.dueMonth().atDay(1), planned.closingOn(), planned.dueOn());
            }
            var byMonth = new HashMap<YearMonth, Invoice>();
            for (var invoice : findForUpdate(userId, cardId, dueMonths, otherInvoiceIds)) {
                if (invoice.getCardId().equals(cardId) && dueMonths.contains(invoice.getDueMonth().atDay(1))) {
                    byMonth.put(invoice.getDueMonth(), invoice);
                }
            }
            if (byMonth.size() == plan.size()) {
                return byMonth;
            }
            if (attempt == LOCK_ATTEMPTS) {
                throw new IllegalStateException("Invoices of card " + cardId + " keep disappearing");
            }
        }
    }

    /** Locks the invoices, in due-month order, to remove installments from them. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.userId = :userId AND i.id IN :ids ORDER BY i.dueMonth, i.id")
    List<Invoice> lockByIds(UUID userId, Collection<UUID> ids);

    @Modifying
    @Query(value = "INSERT INTO invoices (user_id, card_id, due_month, closing_on, due_on)"
            + " VALUES (:userId, :cardId, :dueMonth, :closingOn, :dueOn)"
            + " ON CONFLICT (card_id, due_month) DO NOTHING", nativeQuery = true)
    void insertIfMissing(UUID userId, UUID cardId, LocalDate dueMonth, LocalDate closingOn, LocalDate dueOn);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.userId = :userId"
            + " AND ((i.cardId = :cardId AND i.dueMonth IN :dueMonths) OR i.id IN :otherIds)"
            + " ORDER BY i.dueMonth, i.id")
    List<Invoice> findForUpdate(UUID userId, UUID cardId, Collection<LocalDate> dueMonths,
            Collection<UUID> otherIds);

    /**
     * Removes those of the invoices that have no installment left and are not paid. Call it with the invoices locked
     * and the removed installments flushed.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM invoices i WHERE i.user_id = :userId AND i.id IN (:ids) AND i.paid_on IS NULL"
            + " AND NOT EXISTS (SELECT 1 FROM installments n WHERE n.invoice_id = i.id)", nativeQuery = true)
    int deleteEmpty(UUID userId, Collection<UUID> ids);
}
