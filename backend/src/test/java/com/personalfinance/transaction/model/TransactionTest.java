package com.personalfinance.transaction.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

class TransactionTest {

    private static final UUID USER = UUID.randomUUID();
    private static final LocalDate DUE = LocalDate.of(2026, 12, 5);

    private final Category housing = category("Moradia");
    private final Category leisure = category("Lazer");

    @Test
    void startsAtVersionZero() {
        assertThat(transaction().getVersion()).isZero();
        assertThat(occurrence().getVersion()).isZero();
    }

    @Test
    void eachChangedValueIncrementsTheVersionOnce() {
        var transaction = transaction();

        transaction.update(leisure, "Aluguel", new BigDecimal("10"), DUE);
        assertThat(transaction.getVersion()).isEqualTo(1);
        transaction.update(leisure, "Aluguel novo", new BigDecimal("10"), DUE);
        assertThat(transaction.getVersion()).isEqualTo(2);
        transaction.update(leisure, "Aluguel novo", new BigDecimal("11"), DUE);
        assertThat(transaction.getVersion()).isEqualTo(3);
        transaction.update(leisure, "Aluguel novo", new BigDecimal("11"), DUE.plusDays(1));
        assertThat(transaction.getVersion()).isEqualTo(4);
        transaction.update(housing, "Outro", new BigDecimal("12"), DUE);
        assertThat(transaction.getVersion()).isEqualTo(5);
    }

    @Test
    void theSameValuesKeepTheVersion() {
        var transaction = transaction();

        transaction.update(category(housing.getId()), "Aluguel", new BigDecimal("10.0"), DUE);

        assertThat(transaction.getVersion()).isZero();
        assertThat(transaction.getAmount()).isEqualByComparingTo("10");
    }

    @Test
    void followingTheRuleIncrementsTheVersionOnlyWhenAValueChanges() {
        var occurrence = occurrence();

        occurrence.followRule(housing, "Aluguel", new BigDecimal("10.00"), DUE);
        assertThat(occurrence.getVersion()).isZero();
        occurrence.followRule(housing, "Aluguel", new BigDecimal("20.00"), DUE);
        assertThat(occurrence.getVersion()).isEqualTo(1);
        assertThat(occurrence.isAdjusted()).isFalse();
    }

    @Test
    void settlingSkippingAndUndoingThemKeepTheVersion() {
        var transaction = occurrence();

        transaction.settle(DUE);
        transaction.unsettle();
        transaction.skip();
        transaction.unskip();
        transaction.markAdjusted();

        assertThat(transaction.getVersion()).isZero();
    }

    private Transaction transaction() {
        return new Transaction(USER, housing, "Aluguel", new BigDecimal("10"), DUE, null);
    }

    private Transaction occurrence() {
        return Transaction.occurrence(USER, UUID.randomUUID(), YearMonth.of(2026, 12), housing, "Aluguel",
                new BigDecimal("10.00"), DUE);
    }

    private static Category category(String name) {
        return category(UUID.randomUUID(), name);
    }

    /** Another instance of the same category, as a new request loads it. */
    private static Category category(UUID id) {
        return category(id, "Moradia");
    }

    private static Category category(UUID id, String name) {
        var category = new Category(USER, name, CategoryType.EXPENSE, "#112233");
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }
}
