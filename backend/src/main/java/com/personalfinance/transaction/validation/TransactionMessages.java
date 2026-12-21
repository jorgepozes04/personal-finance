package com.personalfinance.transaction.validation;

/** User-facing messages, about transactions only. */
public final class TransactionMessages {

    public static final String FUTURE = "A data não pode estar no futuro.";
    public static final String NOT_FOUND = "Lançamento não encontrado.";
    public static final String FROM_RULE = "Este lançamento vem de um fixo. Pule-o em vez de excluir.";
    public static final String NOT_FROM_RULE = "Só é possível pular lançamentos fixos.";
    public static final String SETTLED = "Desfaça o pagamento ou recebimento antes de pular.";
    public static final String SKIPPED = "Reative o lançamento antes de quitá-lo.";

    private TransactionMessages() {
    }
}
