package com.personalfinance.category.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.Repository;

import com.personalfinance.category.model.Category;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface CategoryRepository extends Repository<Category, UUID> {

    List<Category> findByUserId(UUID userId);

    Optional<Category> findByIdAndUserId(UUID id, UUID userId);

    /** Locks the row, so that edits of the same category apply one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Category> findForUpdateByIdAndUserId(UUID id, UUID userId);

    <S extends Category> S saveAndFlush(S category);

    <S extends Category> List<S> saveAll(Iterable<S> categories);
}
