package com.personalfinance.category;

import java.util.UUID;

public record CategoryResponse(UUID id, String name, CategoryType type, String color, boolean archived) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getType(), category.getColor(),
                category.isArchived());
    }
}
