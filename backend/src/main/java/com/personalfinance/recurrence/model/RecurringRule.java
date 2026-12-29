package com.personalfinance.recurrence.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;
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

/** An income or expense that repeats every month. Start and end are inclusive; without an end it never stops. */
@Entity
@Table(name = "recurring_rules")
public class RecurringRule {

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

    @Column(name = "day_of_month", nullable = false)
    private int dayOfMonth;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on")
    private LocalDate endsOn;

    /** Grows when a value a person edits changes, so an edit made from an older version can be refused. */
    @Column(nullable = false)
    private long version;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected RecurringRule() {
    }

    /** The values must already be validated: the amount has at most two decimals. */
    public RecurringRule(UUID userId, Category category, String description, BigDecimal amount, int dayOfMonth,
            LocalDate startsOn, LocalDate endsOn) {
        this.userId = userId;
        assign(category, description, amount, dayOfMonth, startsOn, endsOn);
    }

    /**
     * The values must already be validated: the amount has at most two decimals. Increments the version when any value
     * changes, the end included.
     */
    public void update(Category category, String description, BigDecimal amount, int dayOfMonth, LocalDate startsOn,
            LocalDate endsOn) {
        var changed = !this.category.getId().equals(category.getId()) || !this.description.equals(description)
                || this.amount.compareTo(amount) != 0 || this.dayOfMonth != dayOfMonth
                || !this.startsOn.equals(startsOn) || !Objects.equals(this.endsOn, endsOn);
        assign(category, description, amount, dayOfMonth, startsOn, endsOn);
        if (changed) {
            version++;
        }
    }

    private void assign(Category category, String description, BigDecimal amount, int dayOfMonth, LocalDate startsOn,
            LocalDate endsOn) {
        this.category = category;
        this.type = category.getType();
        this.description = description;
        this.amount = amount.setScale(2);
        this.dayOfMonth = dayOfMonth;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
    }

    /** The due date in that month, the last day when the month is too short. Empty outside the start and end. */
    public Optional<LocalDate> dueOn(YearMonth month) {
        var date = month.atDay(Math.min(dayOfMonth, month.lengthOfMonth()));
        var outside = date.isBefore(startsOn) || (endsOn != null && date.isAfter(endsOn));
        return outside ? Optional.empty() : Optional.of(date);
    }

    /** Whether any due date falls between the start and the end. The first one is at most a month after the start. */
    public boolean hasDueDate() {
        var firstMonth = YearMonth.from(startsOn);
        return dueOn(firstMonth).isPresent() || dueOn(firstMonth.plusMonths(1)).isPresent();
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

    public int getDayOfMonth() {
        return dayOfMonth;
    }

    public LocalDate getStartsOn() {
        return startsOn;
    }

    public LocalDate getEndsOn() {
        return endsOn;
    }

    public long getVersion() {
        return version;
    }
}
