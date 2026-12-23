package com.personalfinance.card.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The invoice of a card that is due in a month, the month of the expense (ADR 0003). Its dates are fixed when it is
 * created, so changing the card's days affects only invoices that do not exist yet. Inserted only by
 * {@code InvoiceRepository.lockForPurchase}, so it has no public constructor.
 */
@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "card_id", nullable = false, updatable = false)
    private UUID cardId;

    /** The first day of the month. */
    @Column(name = "due_month", nullable = false, updatable = false)
    private LocalDate dueMonth;

    @Column(name = "closing_on", nullable = false, updatable = false)
    private LocalDate closingOn;

    @Column(name = "due_on", nullable = false, updatable = false)
    private LocalDate dueOn;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected Invoice() {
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

    public YearMonth getDueMonth() {
        return YearMonth.from(dueMonth);
    }

    public LocalDate getClosingOn() {
        return closingOn;
    }

    public LocalDate getDueOn() {
        return dueOn;
    }

    /** Null while unpaid. */
    public LocalDate getPaidOn() {
        return paidOn;
    }

    public boolean isPaid() {
        return paidOn != null;
    }

    /**
     * Marks the invoice as paid on the date, replacing an earlier payment date. Creates no transaction and leaves the
     * installments as they are: they already are the expense (rule 5). The caller checks the date and the closing.
     */
    public void pay(LocalDate paidOn) {
        this.paidOn = paidOn;
    }

    public void unpay() {
        this.paidOn = null;
    }
}
