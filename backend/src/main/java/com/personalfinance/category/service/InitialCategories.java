package com.personalfinance.category.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;
import com.personalfinance.category.repository.CategoryRepository;

/** Keep in sync with V2__create_categories.sql (InitialCategoriesMigrationIT checks it). */
@Component
public class InitialCategories {

    private static final List<Initial> INITIAL = List.of(
            new Initial("Salário", CategoryType.INCOME, "#16a34a"),
            new Initial("Outras entradas", CategoryType.INCOME, "#0d9488"),
            new Initial("Moradia", CategoryType.EXPENSE, "#2563eb"),
            new Initial("Alimentação", CategoryType.EXPENSE, "#ea580c"),
            new Initial("Transporte", CategoryType.EXPENSE, "#7c3aed"),
            new Initial("Saúde", CategoryType.EXPENSE, "#dc2626"),
            new Initial("Lazer", CategoryType.EXPENSE, "#db2777"),
            new Initial("Educação", CategoryType.EXPENSE, "#0891b2"),
            new Initial("Outras despesas", CategoryType.EXPENSE, "#57534e"));

    private final CategoryRepository categories;

    public InitialCategories(CategoryRepository categories) {
        this.categories = categories;
    }

    public void createFor(UUID userId) {
        categories.saveAll(INITIAL.stream()
                .map(c -> new Category(userId, c.name(), c.type(), c.color()))
                .toList());
    }

    private record Initial(String name, CategoryType type, String color) {
    }
}
