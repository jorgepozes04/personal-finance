package com.personalfinance.category.validation;

/** User-facing messages for categories, including choosing one in any request that has one. */
public final class CategoryMessages {

    public static final String NOT_FOUND = "Categoria não encontrada.";
    public static final String DUPLICATE = "Já existe uma categoria com este nome. Ela pode estar arquivada.";
    public static final String REQUIRED = "Escolha uma categoria.";
    public static final String ARCHIVED = "Esta categoria está arquivada.";

    private CategoryMessages() {
    }
}
