package com.personalfinance.card.validation;

/** User-facing messages about card purchases. */
public final class PurchaseMessages {

    public static final String NOT_FOUND = "Compra não encontrada.";
    public static final String INSTALLMENT_COUNT = "Informe de 1 a 24 parcelas.";
    public static final String MINIMUM_INSTALLMENT = "Cada parcela precisa ter pelo menos R$ 0,01.";
    public static final String EXPENSE_CATEGORY = "Escolha uma categoria de saída.";
    public static final String LANDS_IN_PAID_INVOICE =
            "A compra cairia numa fatura já paga. Desfaça o pagamento dela antes.";
    public static final String LOCKED = "Esta compra está numa fatura paga. Desfaça o pagamento antes de alterá-la.";

    private PurchaseMessages() {
    }
}
