package com.personalfinance.card.validation;

/** User-facing messages about invoices. */
public final class InvoiceMessages {

    public static final String NOT_FOUND = "Fatura não encontrada.";
    public static final String NOT_CLOSED = "A fatura ainda não fechou.";
    public static final String BEFORE_CLOSING = "O pagamento não pode ser antes do fechamento da fatura.";

    private InvoiceMessages() {
    }
}
