package com.personalfinance.card.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "credit_cards")
public class CreditCard {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private String name;

    @Column(name = "limit_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal limit;

    @Column(name = "closing_day", nullable = false)
    private int closingDay;

    @Column(name = "due_day", nullable = false)
    private int dueDay;

    @Column(nullable = false)
    private boolean archived;

    /** Grows when a value a person edits changes, so an edit made from an older version can be refused. */
    @Column(nullable = false)
    private long version;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected CreditCard() {
    }

    /** The values must already be validated: the limit is positive with at most two decimals. */
    public CreditCard(UUID userId, String name, BigDecimal limit, int closingDay, int dueDay) {
        this.userId = userId;
        assign(name, limit, closingDay, dueDay, false);
    }

    /**
     * The values must already be validated: the limit is positive with at most two decimals. Increments the version
     * when any value changes, archiving included.
     */
    public void update(String name, BigDecimal limit, int closingDay, int dueDay, boolean archived) {
        if (!this.name.equals(name) || this.limit.compareTo(limit) != 0 || this.closingDay != closingDay
                || this.dueDay != dueDay || this.archived != archived) {
            version++;
        }
        assign(name, limit, closingDay, dueDay, archived);
    }

    private void assign(String name, BigDecimal limit, int closingDay, int dueDay, boolean archived) {
        this.name = name;
        this.limit = limit.setScale(2);
        this.closingDay = closingDay;
        this.dueDay = dueDay;
        this.archived = archived;
    }

    /** The date the invoice of the month closes. */
    public LocalDate closingOn(YearMonth month) {
        return InvoiceDates.closingOn(closingDay, month);
    }

    /** The due date of the invoice that closes on the given date. */
    public LocalDate dueOnAfterClosing(LocalDate closingOn) {
        return InvoiceDates.dueOnAfterClosing(closingDay, dueDay, closingOn);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getLimit() {
        return limit;
    }

    public int getClosingDay() {
        return closingDay;
    }

    public int getDueDay() {
        return dueDay;
    }

    public boolean isArchived() {
        return archived;
    }

    public long getVersion() {
        return version;
    }
}
