package com.personalfinance.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.personalfinance.category.model.CategoryColors;
import com.personalfinance.category.model.CategoryType;
import com.personalfinance.shared.validation.NoControlCharacters;

public record CreateCategoryRequest(
        @NotBlank(message = "Informe um nome.")
        @Size(max = 60, message = "O nome deve ter no máximo 60 caracteres.")
        @NoControlCharacters
        String name,

        @NotNull(message = "Escolha o tipo.")
        CategoryType type,

        @NotNull(message = "Escolha uma cor.")
        @Pattern(regexp = CategoryColors.PATTERN, message = "Escolha uma cor.")
        String color) {

    public CreateCategoryRequest {
        name = name == null ? null : name.strip();
        color = CategoryColors.normalize(color);
    }
}
