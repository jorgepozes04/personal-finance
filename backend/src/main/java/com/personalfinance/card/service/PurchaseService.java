package com.personalfinance.card.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.card.dto.PurchaseRequest;
import com.personalfinance.card.dto.UpdatePurchaseRequest;
import com.personalfinance.card.model.CardPurchase;
import com.personalfinance.card.model.CreditCard;
import com.personalfinance.card.model.InstallmentPlan;
import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;
import com.personalfinance.card.model.Invoice;
import com.personalfinance.card.repository.InvoiceRepository;
import com.personalfinance.card.repository.PurchaseRepository;
import com.personalfinance.card.validation.CardMessages;
import com.personalfinance.card.validation.PurchaseMessages;
import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;
import com.personalfinance.category.service.CategoryService;
import com.personalfinance.shared.database.Constraints;
import com.personalfinance.shared.exception.ConcurrentChangeException;
import com.personalfinance.shared.exception.ConflictException;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.exception.StaleVersionException;
import com.personalfinance.shared.validation.FieldMessages;

/**
 * Purchases and their installments. Every write locks the purchase first, then the invoices involved, in due-month
 * order; invoices left without installments are removed. With the invoices locked, a purchase in a paid invoice is
 * refused (rule 9), and so is one that would land in a paid invoice. A purchase never lands in an invoice whose stored
 * closing is on or before its date (rule 3), even when the card's days changed after that invoice was created.
 */
@Service
public class PurchaseService {

    /**
     * How many months a plan moves at most. A stored invoice closes at most about a month before its due month, so
     * two moves always reach one that closes after the purchase.
     */
    private static final int MAX_SHIFTS = 3;

    private final PurchaseRepository purchases;
    private final InvoiceRepository invoices;
    private final CardService cards;
    private final CategoryService categories;
    private final Clock clock;

    public PurchaseService(PurchaseRepository purchases, InvoiceRepository invoices, CardService cards,
            CategoryService categories, Clock clock) {
        this.purchases = purchases;
        this.invoices = invoices;
        this.cards = cards;
        this.categories = categories;
        this.clock = clock;
    }

    /** With its category, installments and their invoices. */
    @Transactional(readOnly = true)
    public CardPurchase get(UUID userId, UUID id) {
        return purchases.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(PurchaseMessages.NOT_FOUND));
    }

    @Transactional
    public CardPurchase create(UUID userId, PurchaseRequest request) {
        var card = cards.requireUsable(userId, request.cardId(), null);
        var category = requireExpenseCategory(userId, request.categoryId(), null);
        try {
            var locked = lockPlan(userId, card,
                    plan(request.amount(), request.installmentCount(), request.purchasedOn(), card),
                    request.purchasedOn(), List.of());
            refuseIfAnyPaid(locked.invoicesByMonth().values());
            var purchase = new CardPurchase(userId, card.getId(), category, request.description(), request.amount(),
                    request.installmentCount(), request.purchasedOn());
            purchase.addInstallments(locked.plan(), locked.invoicesByMonth());
            return purchases.saveAndFlush(purchase);
        } catch (DataIntegrityViolationException e) {
            throw cardDeletedMeanwhile(e);
        }
    }

    /**
     * Replaces the installments. The invoices the purchase leaves are removed when left empty. An edit from an older
     * version of the purchase changes nothing.
     */
    @Transactional
    public CardPurchase update(UUID userId, UUID id, UpdatePurchaseRequest request) {
        var purchase = findForUpdate(userId, id);
        StaleVersionException.check(purchase.getVersion(), request.version());
        var card = cards.requireUsable(userId, request.cardId(), cards.get(userId, purchase.getCardId()));
        var category = requireExpenseCategory(userId, request.categoryId(), purchase.getCategory());
        var oldInvoiceIds = purchases.findInvoiceIds(userId, id);
        try {
            var locked = lockPlan(userId, card,
                    plan(request.amount(), request.installmentCount(), request.purchasedOn(), card),
                    request.purchasedOn(), oldInvoiceIds);
            requireUnlocked(userId, oldInvoiceIds);
            refuseIfAnyPaid(locked.invoicesByMonth().values());

            purchase.clearInstallments();
            purchases.flush();
            purchase.update(card.getId(), category, request.description(), request.amount(),
                    request.installmentCount(), request.purchasedOn());
            purchase.addInstallments(locked.plan(), locked.invoicesByMonth());
            purchases.saveAndFlush(purchase);
        } catch (DataIntegrityViolationException e) {
            throw cardDeletedMeanwhile(e);
        }
        removeEmpty(userId, oldInvoiceIds);
        return purchase;
    }

    /** The installments go with the purchase, and so do the invoices left empty. */
    @Transactional
    public void delete(UUID userId, UUID id) {
        var purchase = findForUpdate(userId, id);
        var invoiceIds = purchases.findInvoiceIds(userId, id);
        if (invoices.lockByIds(userId, invoiceIds).stream().anyMatch(Invoice::isPaid)) {
            throw new ConflictException(PurchaseMessages.LOCKED);
        }
        purchases.delete(purchase);
        purchases.flush();
        removeEmpty(userId, invoiceIds);
    }

    /** Locks the purchase row. Its installments and invoices are not loaded, so the invoices can be locked next. */
    private CardPurchase findForUpdate(UUID userId, UUID id) {
        var purchase = purchases.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(PurchaseMessages.NOT_FOUND));
        Hibernate.initialize(purchase.getCategory());
        return purchase;
    }

    private Category requireExpenseCategory(UUID userId, UUID categoryId, Category current) {
        var category = categories.requireUsable(userId, categoryId, current);
        if (category.getType() != CategoryType.EXPENSE) {
            throw new InvalidFieldException("categoryId", PurchaseMessages.EXPENSE_CATEGORY);
        }
        return category;
    }

    private List<PlannedInstallment> plan(BigDecimal amount, int installmentCount, LocalDate purchasedOn,
            CreditCard card) {
        if (!InstallmentPlan.hasAtLeastOneCentEach(amount, installmentCount)) {
            throw new InvalidFieldException("installmentCount", PurchaseMessages.MINIMUM_INSTALLMENT);
        }
        if (purchasedOn.isAfter(LocalDate.now(clock))) {
            throw new InvalidFieldException("purchasedOn", FieldMessages.FUTURE);
        }
        return InstallmentPlan.of(amount, installmentCount, purchasedOn, card.getClosingDay(), card.getDueDay());
    }

    /**
     * Locks the invoices of the plan, and {@code otherInvoiceIds} with them. An invoice keeps the dates it was created
     * with, so after the card's days change the first invoice of the plan may already exist and have closed on or
     * before the purchase date. By rule 3 the purchase then belongs to the following invoice: the plan moves one month
     * later and the invoices are locked again, until its first invoice closes after the purchase.
     */
    private LockedPlan lockPlan(UUID userId, CreditCard card, List<PlannedInstallment> plan, LocalDate purchasedOn,
            List<UUID> otherInvoiceIds) {
        for (var shift = 0; ; shift++) {
            var invoicesByMonth = invoices.lockForPurchase(userId, card.getId(), plan, otherInvoiceIds);
            var first = invoicesByMonth.get(plan.get(0).dueMonth());
            if (first.getClosingOn().isAfter(purchasedOn)) {
                return new LockedPlan(plan, invoicesByMonth);
            }
            if (shift == MAX_SHIFTS) {
                throw new ConcurrentChangeException();
            }
            plan = InstallmentPlan.oneMonthLater(plan, card.getClosingDay(), card.getDueDay());
        }
    }

    private record LockedPlan(List<PlannedInstallment> plan, Map<YearMonth, Invoice> invoicesByMonth) {
    }

    /**
     * The card was found usable, but deleted before its invoice or purchase was inserted: the foreign keys refuse
     * them, and the request is answered as if the card had never existed. Other violations are rethrown.
     */
    private static RuntimeException cardDeletedMeanwhile(DataIntegrityViolationException e) {
        if (CardService.CARD_FOREIGN_KEYS.stream().anyMatch(name -> Constraints.isViolated(e, name))) {
            return new InvalidFieldException("cardId", CardMessages.REQUIRED);
        }
        return e;
    }

    /** The invoices were just locked, so their payment is the latest one. */
    private static void refuseIfAnyPaid(Collection<Invoice> lockedInvoices) {
        if (lockedInvoices.stream().anyMatch(Invoice::isPaid)) {
            throw new ConflictException(PurchaseMessages.LANDS_IN_PAID_INVOICE);
        }
    }

    /** A purchase with an installment in a paid invoice cannot change (rule 9). Call it with the invoices locked. */
    private void requireUnlocked(UUID userId, List<UUID> invoiceIds) {
        if (!invoiceIds.isEmpty() && invoices.anyPaid(userId, invoiceIds)) {
            throw new ConflictException(PurchaseMessages.LOCKED);
        }
    }

    private void removeEmpty(UUID userId, List<UUID> invoiceIds) {
        if (!invoiceIds.isEmpty()) {
            invoices.deleteEmpty(userId, invoiceIds);
        }
    }
}
