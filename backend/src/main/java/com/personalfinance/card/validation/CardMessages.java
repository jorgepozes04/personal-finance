package com.personalfinance.card.validation;

/** User-facing messages about cards. */
public final class CardMessages {

    public static final String REQUIRED = "Escolha um cartão.";
    public static final String ARCHIVED = "Este cartão está arquivado.";
    public static final String NOT_FOUND = "Cartão não encontrado.";
    public static final String DUPLICATE = "Já existe um cartão com este nome.";
    public static final String HAS_PURCHASES = "Este cartão tem compras. Arquive-o em vez de excluir.";

    private CardMessages() {
    }
}
