package com.personalfinance.recurrence.validation;

/** User-facing messages about recurring rules. */
public final class RecurringRuleMessages {

    public static final String DAY = "Informe um dia de 1 a 31.";
    public static final String END_BEFORE_START = "O fim não pode ser antes do início.";
    public static final String NO_DUE_DATE = "Nenhum vencimento cai entre o início e o fim.";
    public static final String NOT_FOUND = "Lançamento fixo não encontrado.";

    private RecurringRuleMessages() {
    }
}
