package com.personalfinance.shared.validation;

/** User-facing messages of fields that more than one feature has. */
public final class FieldMessages {

    public static final String AMOUNT = "Informe um valor entre 0,01 e 9.999.999.999,99.";
    public static final String DATE = "Informe uma data válida.";
    public static final String DAY = "Informe um dia de 1 a 31.";
    public static final String FUTURE = "A data não pode estar no futuro.";
    public static final String VERSION = "Recarregue a página e tente de novo.";

    private FieldMessages() {
    }
}
