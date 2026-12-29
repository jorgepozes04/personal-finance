package com.personalfinance.category.service;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.category.dto.CreateCategoryRequest;
import com.personalfinance.category.dto.UpdateCategoryRequest;
import com.personalfinance.category.model.Category;
import com.personalfinance.category.repository.CategoryRepository;
import com.personalfinance.category.validation.CategoryMessages;
import com.personalfinance.shared.database.Constraints;
import com.personalfinance.shared.exception.ConflictException;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.exception.StaleVersionException;

@Service
public class CategoryService {

    static final String NOT_FOUND = "Categoria não encontrada.";
    private static final String DUPLICATE = "Já existe uma categoria com este nome. Ela pode estar arquivada.";
    private static final String UNIQUE_NAME = "categories_user_type_name_key";

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /** Income first, then by name ignoring case. Sorted here because the enum is stored as text. */
    public List<Category> list(UUID userId) {
        var collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(Collator.SECONDARY);
        return categories.findByUserId(userId).stream()
                .sorted(Comparator.comparing(Category::getType).thenComparing(Category::getName, collator))
                .toList();
    }

    @Transactional
    public Category create(UUID userId, CreateCategoryRequest request) {
        return save(new Category(userId, request.name(), request.type(), request.color()));
    }

    @Transactional
    public Category update(UUID userId, UUID id, UpdateCategoryRequest request) {
        var category = categories.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        StaleVersionException.check(category.getVersion(), request.version());
        category.update(request.name(), request.color(), request.archived());
        return save(category);
    }

    /** The category must be the user's own, and not archived unless it is {@code current}, which may be null. */
    public Category requireUsable(UUID userId, UUID categoryId, Category current) {
        var category = categories.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new InvalidFieldException("categoryId", CategoryMessages.REQUIRED));
        var alreadyUsed = current != null && current.getId().equals(category.getId());
        if (category.isArchived() && !alreadyUsed) {
            throw new InvalidFieldException("categoryId", CategoryMessages.ARCHIVED);
        }
        return category;
    }

    /** The unique index is the only duplicate check, so concurrent requests are safe too. */
    private Category save(Category category) {
        try {
            return categories.saveAndFlush(category);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.isViolated(e, UNIQUE_NAME)) {
                throw new ConflictException(DUPLICATE, e);
            }
            throw e;
        }
    }
}
