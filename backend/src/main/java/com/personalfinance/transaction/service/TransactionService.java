package com.personalfinance.transaction.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.repository.CategoryRepository;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.transaction.dto.CreateTransactionRequest;
import com.personalfinance.transaction.dto.UpdateTransactionRequest;
import com.personalfinance.transaction.model.Transaction;
import com.personalfinance.transaction.repository.TransactionRepository;
import com.personalfinance.transaction.validation.TransactionMessages;

@Service
public class TransactionService {

    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final Clock clock;

    public TransactionService(TransactionRepository transactions, CategoryRepository categories, Clock clock) {
        this.transactions = transactions;
        this.categories = categories;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Transaction> list(UUID userId, YearMonth month) {
        return transactions.findByUserIdAndDueOnBetweenOrderByDueOnAscCreatedAtAscIdAsc(userId, month.atDay(1),
                month.atEndOfMonth());
    }

    @Transactional(readOnly = true)
    public Transaction get(UUID userId, UUID id) {
        return find(userId, id);
    }

    @Transactional
    public Transaction create(UUID userId, CreateTransactionRequest request) {
        requireNotFuture(request.settledOn());
        var category = usableCategory(userId, request.categoryId(), null);
        return transactions.saveAndFlush(new Transaction(userId, category, request.description(), request.amount(),
                request.dueOn(), request.settledOn()));
    }

    @Transactional
    public Transaction update(UUID userId, UUID id, UpdateTransactionRequest request) {
        var transaction = findForUpdate(userId, id);
        var category = usableCategory(userId, request.categoryId(), transaction.getCategory());
        transaction.update(category, request.description(), request.amount(), request.dueOn());
        return transactions.saveAndFlush(transaction);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        transactions.delete(findForUpdate(userId, id));
    }

    @Transactional
    public Transaction settle(UUID userId, UUID id, LocalDate date) {
        var transaction = findForUpdate(userId, id);
        requireNotFuture(date);
        transaction.settle(date);
        return transactions.saveAndFlush(transaction);
    }

    @Transactional
    public Transaction unsettle(UUID userId, UUID id) {
        var transaction = findForUpdate(userId, id);
        transaction.unsettle();
        return transactions.saveAndFlush(transaction);
    }

    private Transaction find(UUID userId, UUID id) {
        return transactions.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(TransactionMessages.NOT_FOUND));
    }

    /** Locks the row until the end of the transaction. The category is loaded apart, without a lock. */
    private Transaction findForUpdate(UUID userId, UUID id) {
        var transaction = transactions.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(TransactionMessages.NOT_FOUND));
        Hibernate.initialize(transaction.getCategory());
        return transaction;
    }

    /** The category must be the user's own, and not archived unless the transaction already uses it. */
    private Category usableCategory(UUID userId, UUID categoryId, Category current) {
        var category = categories.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new InvalidFieldException("categoryId", TransactionMessages.CATEGORY));
        var alreadyUsed = current != null && current.getId().equals(category.getId());
        if (category.isArchived() && !alreadyUsed) {
            throw new InvalidFieldException("categoryId", TransactionMessages.ARCHIVED_CATEGORY);
        }
        return category;
    }

    private void requireNotFuture(LocalDate date) {
        if (date != null && date.isAfter(LocalDate.now(clock))) {
            throw new InvalidFieldException("settledOn", TransactionMessages.FUTURE);
        }
    }
}
