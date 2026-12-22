package com.personalfinance.card.validation;

/** User-facing messages about card purchases. */
public final class PurchaseMessages {

    public static final String NOT_FOUND = "Compra não encontrada.";
    public static final String INSTALLMENT_COUNT = "Informe de 1 a 24 parcelas.";
    public static final String MINIMUM_INSTALLMENT = "Cada parcela precisa ter pelo menos R$ 0,01.";
    public static final String EXPENSE_CATEGORY = "Escolha uma categoria de saída.";

    private PurchaseMessages() {
    }
}
