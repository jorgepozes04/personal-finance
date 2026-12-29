package com.personalfinance.transaction.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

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
import jakarta.persistence.Table;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    /** Copied from the category: the composite foreign key makes the database check that they agree. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoryType type;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_on", nullable = false)
    private LocalDate dueOn;

    @Column(name = "settled_on")
    private LocalDate settledOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    /** The rule this is an occurrence of. Null for an ordinary transaction. */
    @Column(name = "rule_id", updatable = false)
    private UUID ruleId;

    /** First day of the month the occurrence stands for, even if its due date moves to another month. */
    @Column(name = "reference_month", updatable = false)
    private LocalDate referenceMonth;

    /** Set when a person changes an occurrence, so editing its rule leaves it alone. */
    @Column(nullable = false)
    private boolean adjusted;

    /** Grows when a value a person or the rule edits changes. Settling or skipping does not change it. */
    @Column(nullable = false)
    private long version;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    /** The values must already be validated: the amount has at most two decimals. */
    public Transaction(UUID userId, Category category, String description, BigDecimal amount, LocalDate dueOn,
            LocalDate settledOn) {
        this.userId = userId;
        assign(category, description, amount.setScale(2), dueOn);
        this.settledOn = settledOn;
        this.status = settledOn == null ? TransactionStatus.PENDING : TransactionStatus.SETTLED;
    }

    /** The pending transaction of a recurring rule in that month. */
    public static Transaction occurrence(UUID userId, UUID ruleId, YearMonth month, Category category,
            String description, BigDecimal amount, LocalDate dueOn) {
        var transaction = new Transaction(userId, category, description, amount, dueOn, null);
        transaction.ruleId = ruleId;
        transaction.referenceMonth = month.atDay(1);
        return transaction;
    }

    /** Marks an occurrence as adjusted, and increments the version, when any of the four values changes. */
    public void update(Category category, String description, BigDecimal amount, LocalDate dueOn) {
        if (change(category, description, amount.setScale(2), dueOn) && ruleId != null) {
            adjusted = true;
        }
    }

    /** Gives an occurrence the new values of its rule, without marking it as adjusted. */
    public void followRule(Category category, String description, BigDecimal amount, LocalDate dueOn) {
        change(category, description, amount, dueOn);
    }

    /** Reactivates a skipped transaction with the values it has. */
    public void unskip() {
        this.status = TransactionStatus.PENDING;
    }

    /** Makes an occurrence keep its values when its rule is edited. */
    public void markAdjusted() {
        this.adjusted = true;
    }

    /** Answers whether any value changed. A change increments the version. */
    private boolean change(Category category, String description, BigDecimal amount, LocalDate dueOn) {
        var changed = !this.category.getId().equals(category.getId()) || !this.description.equals(description)
                || this.amount.compareTo(amount) != 0 || !this.dueOn.equals(dueOn);
        assign(category, description, amount, dueOn);
        if (changed) {
            version++;
        }
        return changed;
    }

    private void assign(Category category, String description, BigDecimal amount, LocalDate dueOn) {
        this.category = category;
        this.type = category.getType();
        this.description = description;
        this.amount = amount;
        this.dueOn = dueOn;
    }

    public void settle(LocalDate date) {
        this.settledOn = date;
        this.status = TransactionStatus.SETTLED;
    }

    public void unsettle() {
        this.settledOn = null;
        this.status = TransactionStatus.PENDING;
    }

    public void skip() {
        this.settledOn = null;
        this.status = TransactionStatus.SKIPPED;
    }

    public UUID getId() {
        return id;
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

    public LocalDate getDueOn() {
        return dueOn;
    }

    public LocalDate getSettledOn() {
        return settledOn;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public UUID getRuleId() {
        return ruleId;
    }

    public boolean isAdjusted() {
        return adjusted;
    }

    public YearMonth getReferenceMonth() {
        return referenceMonth == null ? null : YearMonth.from(referenceMonth);
    }

    public long getVersion() {
        return version;
    }
}
