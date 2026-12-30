package com.personalfinance.card.repository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import jakarta.persistence.LockModeType;

import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;
import com.personalfinance.card.model.Installment;
import com.personalfinance.card.model.Invoice;
import com.personalfinance.card.model.InvoiceSummary;
import com.personalfinance.shared.exception.ConcurrentChangeException;

/**
 * Not a JpaRepository: owned tables must never be read by id alone (ADR 0004).
 *
 * <p>The lock on invoice rows serializes everything that changes an invoice: purchases that land in it or leave it,
 * and payments. Rows are always locked in due-month order, in one statement, so two requests never wait for each
 * other in a cycle. A purchase whose plan moves one month later ({@code PurchaseService}) locks a second time, while
 * holding the first set: the only new row is the month after its last installment, so the order still holds, except
 * when an edited purchase leaves invoices due after that month; PostgreSQL then detects a cycle, if one forms, and
 * fails one of the two requests. Lock before loading any {@link Invoice} in the transaction: a locking query returns an entity that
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
                throw new ConcurrentChangeException();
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

    /** Whether any of the invoices is paid, read from the database: call it with the invoices locked. */
    @Query("SELECT count(i) > 0 FROM Invoice i WHERE i.userId = :userId AND i.id IN :ids AND i.paidOn IS NOT NULL")
    boolean anyPaid(UUID userId, Collection<UUID> ids);

    String SUMMARY = "SELECT new com.personalfinance.card.model.InvoiceSummary(i, c.name,"
            + " (SELECT coalesce(sum(n.amount), 0) FROM Installment n WHERE n.invoice = i))"
            + " FROM Invoice i JOIN CreditCard c ON c.id = i.cardId AND c.userId = i.userId"
            + " WHERE i.userId = :userId";

    /** The card's invoices, by due month. */
    @Query(SUMMARY + " AND i.cardId = :cardId ORDER BY i.dueMonth")
    List<InvoiceSummary> findSummariesByCard(UUID userId, UUID cardId);

    /** The invoices due in the month ({@code dueMonth} is its first day), of every card, in no particular order. */
    @Query(SUMMARY + " AND i.dueMonth = :dueMonth")
    List<InvoiceSummary> findSummariesByDueMonth(UUID userId, LocalDate dueMonth);

    @Query(SUMMARY + " AND i.id = :id")
    Optional<InvoiceSummary> findSummary(UUID userId, UUID id);

    /** With their purchases and categories, by purchase date, description and number. */
    @Query("SELECT n FROM Installment n JOIN FETCH n.purchase p JOIN FETCH p.category"
            + " WHERE n.userId = :userId AND n.invoice.id = :invoiceId"
            + " ORDER BY p.purchasedOn, p.description, n.number, n.id")
    List<Installment> findInstallments(UUID userId, UUID invoiceId);

    /**
     * Removes those of the invoices that have no installment left and are not paid. Call it with the invoices locked
     * and the removed installments flushed.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM invoices i WHERE i.user_id = :userId AND i.id IN (:ids) AND i.paid_on IS NULL"
            + " AND NOT EXISTS (SELECT 1 FROM installments n WHERE n.invoice_id = i.id)", nativeQuery = true)
    int deleteEmpty(UUID userId, Collection<UUID> ids);
}
