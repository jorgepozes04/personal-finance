package com.personalfinance.category.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.personalfinance.category.model.Category;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface CategoryRepository extends Repository<Category, UUID> {

    List<Category> findByUserId(UUID userId);

    Optional<Category> findByIdAndUserId(UUID id, UUID userId);

    <S extends Category> S saveAndFlush(S category);

    <S extends Category> List<S> saveAll(Iterable<S> categories);
}
