package com.personalfinance.card.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.card.dto.PurchaseRequest;
import com.personalfinance.card.model.CardPurchase;
import com.personalfinance.card.model.CreditCard;
import com.personalfinance.card.model.InstallmentPlan;
import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;
import com.personalfinance.card.model.Invoice;
import com.personalfinance.card.repository.InvoiceRepository;
import com.personalfinance.card.repository.PurchaseRepository;
import com.personalfinance.card.validation.PurchaseMessages;
import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;
import com.personalfinance.category.service.CategoryService;
import com.personalfinance.shared.exception.ConflictException;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.validation.FieldMessages;

/**
 * Purchases and their installments. Every write locks the purchase first, then the invoices involved, in due-month
 * order; invoices left without installments are removed. With the invoices locked, a purchase in a paid invoice is
 * refused (rule 9), and so is one that would land in a paid invoice.
 */
@Service
public class PurchaseService {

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
        var plan = plan(request, card);
        var invoicesByMonth = invoices.lockForPurchase(userId, card.getId(), plan);
        refuseIfAnyPaid(invoicesByMonth.values());
        var purchase = new CardPurchase(userId, card.getId(), category, request.description(), request.amount(),
                request.installmentCount(), request.purchasedOn());
        purchase.addInstallments(plan, invoicesByMonth);
        return purchases.saveAndFlush(purchase);
    }

    /** Replaces the installments. The invoices the purchase leaves are removed when left empty. */
    @Transactional
    public CardPurchase update(UUID userId, UUID id, PurchaseRequest request) {
        var purchase = findForUpdate(userId, id);
        var card = cards.requireUsable(userId, request.cardId(), cards.get(userId, purchase.getCardId()));
        var category = requireExpenseCategory(userId, request.categoryId(), purchase.getCategory());
        var plan = plan(request, card);
        var oldInvoiceIds = purchases.findInvoiceIds(userId, id);
        var invoicesByMonth = invoices.lockForPurchase(userId, card.getId(), plan, oldInvoiceIds);
        requireUnlocked(userId, oldInvoiceIds);
        refuseIfAnyPaid(invoicesByMonth.values());

        purchase.clearInstallments();
        purchases.flush();
        purchase.update(card.getId(), category, request.description(), request.amount(), request.installmentCount(),
                request.purchasedOn());
        purchase.addInstallments(plan, invoicesByMonth);
        purchases.saveAndFlush(purchase);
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

    private List<PlannedInstallment> plan(PurchaseRequest request, CreditCard card) {
        if (!InstallmentPlan.hasAtLeastOneCentEach(request.amount(), request.installmentCount())) {
            throw new InvalidFieldException("installmentCount", PurchaseMessages.MINIMUM_INSTALLMENT);
        }
        if (request.purchasedOn().isAfter(LocalDate.now(clock))) {
            throw new InvalidFieldException("purchasedOn", FieldMessages.FUTURE);
        }
        return InstallmentPlan.of(request.amount(), request.installmentCount(), request.purchasedOn(),
                card.getClosingDay(), card.getDueDay());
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
