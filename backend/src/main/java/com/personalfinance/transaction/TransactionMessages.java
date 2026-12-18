package com.personalfinance.transaction;

/** User-facing messages, shared by the requests and the service. */
final class TransactionMessages {

    static final String AMOUNT = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    static final String DATE = "Informe uma data válida.";
    static final String CATEGORY = "Escolha uma categoria.";
    static final String ARCHIVED_CATEGORY = "Esta categoria está arquivada.";
    static final String FUTURE = "A data não pode estar no futuro.";
    static final String NOT_FOUND = "Lançamento não encontrado.";

    private TransactionMessages() {
    }
}
