package com.personalfinance.card.model;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One part of a purchase, in the invoice of the month it is due. Not a transaction (ADR 0003). */
@Entity
@Table(name = "installments")
public class Installment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_id", nullable = false, updatable = false)
    private CardPurchase purchase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    /** From 1 to the purchase's installment count. */
    @Column(nullable = false, updatable = false)
    private int number;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    protected Installment() {
    }

    Installment(CardPurchase purchase, Invoice invoice, int number, BigDecimal amount) {
        this.userId = purchase.getUserId();
        this.purchase = purchase;
        this.invoice = invoice;
        this.number = number;
        this.amount = amount;
    }

    public UUID getId() {
        return id;
    }

    public CardPurchase getPurchase() {
        return purchase;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public int getNumber() {
        return number;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
