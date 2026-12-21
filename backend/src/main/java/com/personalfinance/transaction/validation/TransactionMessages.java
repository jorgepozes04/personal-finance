package com.personalfinance.transaction.validation;

/** User-facing messages, shared by the requests and the service. */
public final class TransactionMessages {

    public static final String AMOUNT = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    public static final String DATE = "Informe uma data válida.";
    public static final String CATEGORY = "Escolha uma categoria.";
    public static final String ARCHIVED_CATEGORY = "Esta categoria está arquivada.";
    public static final String FUTURE = "A data não pode estar no futuro.";
    public static final String NOT_FOUND = "Lançamento não encontrado.";

    private TransactionMessages() {
    }
}
