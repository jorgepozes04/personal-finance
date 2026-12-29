package com.personalfinance.card.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;
import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

/** An expense on a card, paid in installments. Not a transaction: each installment belongs to an invoice. */
@Entity
@Table(name = "card_purchases")
public class CardPurchase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    /** Always EXPENSE: the composite foreign key makes the database check the category's type. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CategoryType type = CategoryType.EXPENSE;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "installment_count", nullable = false)
    private int installmentCount;

    @Column(name = "purchased_on", nullable = false)
    private LocalDate purchasedOn;

    /** Grows when a value a person edits changes, so an edit made from an older version can be refused. */
    @Column(nullable = false)
    private long version;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("number")
    private List<Installment> installments = new ArrayList<>();

    protected CardPurchase() {
    }

    /** The values must already be validated: the category is an expense one and the amount has two decimals. */
    public CardPurchase(UUID userId, UUID cardId, Category category, String description, BigDecimal amount,
            int installmentCount, LocalDate purchasedOn) {
        this.userId = userId;
        assign(cardId, category, description, amount, installmentCount, purchasedOn);
    }

    /**
     * Changes the values only; the caller replaces the installments. Increments the version when any value changes,
     * the card and the category included.
     */
    public void update(UUID cardId, Category category, String description, BigDecimal amount, int installmentCount,
            LocalDate purchasedOn) {
        var changed = !this.cardId.equals(cardId) || !this.category.getId().equals(category.getId())
                || !this.description.equals(description) || this.amount.compareTo(amount) != 0
                || this.installmentCount != installmentCount || !this.purchasedOn.equals(purchasedOn);
        assign(cardId, category, description, amount, installmentCount, purchasedOn);
        if (changed) {
            version++;
        }
    }

    private void assign(UUID cardId, Category category, String description, BigDecimal amount, int installmentCount,
            LocalDate purchasedOn) {
        if (category.getType() != CategoryType.EXPENSE) {
            throw new IllegalArgumentException("A purchase needs an expense category");
        }
        this.cardId = cardId;
        this.category = category;
        this.description = description;
        this.amount = amount.setScale(2);
        this.installmentCount = installmentCount;
        this.purchasedOn = purchasedOn;
    }

    /**
     * Removes every installment. Flush before {@link #addInstallments}, so the old rows are deleted before the new
     * ones take their numbers.
     */
    public void clearInstallments() {
        installments.clear();
    }

    /** Adds one installment per planned one, in the invoice of its due month, which must be in {@code invoices}. */
    public void addInstallments(List<PlannedInstallment> plan, Map<YearMonth, Invoice> invoices) {
        for (var planned : plan) {
            var invoice = invoices.get(planned.dueMonth());
            if (invoice == null) {
                throw new IllegalArgumentException("No invoice for " + planned.dueMonth());
            }
            installments.add(new Installment(this, invoice, planned.number(), planned.amount()));
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getCardId() {
        return cardId;
    }

    public Category getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public int getInstallmentCount() {
        return installmentCount;
    }

    public LocalDate getPurchasedOn() {
        return purchasedOn;
    }

    /** By number. */
    public List<Installment> getInstallments() {
        return Collections.unmodifiableList(installments);
    }

    public long getVersion() {
        return version;
    }
}
