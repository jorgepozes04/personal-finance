package com.personalfinance.category.dto;

import java.util.UUID;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

public record CategoryResponse(UUID id, String name, CategoryType type, String color, boolean archived,
        long version) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getType(), category.getColor(),
                category.isArchived(), category.getVersion());
    }
}
