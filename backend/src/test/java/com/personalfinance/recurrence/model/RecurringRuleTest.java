package com.personalfinance.recurrence.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

class RecurringRuleTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 1);
    private static final LocalDate END = LocalDate.of(2027, 12, 31);

    @ParameterizedTest
    @CsvSource({ "2027-02,2027-02-28", "2028-02,2028-02-29", "2027-03,2027-03-31", "2027-04,2027-04-30" })
    void day31IsTheLastDayOfShortMonthsOnly(YearMonth month, LocalDate expected) {
        assertThat(rule(31, "2026-12-01", null).dueOn(month)).contains(expected);
    }

    @Test
    void aDueDateBeforeTheStartDoesNotCount() {
        var rule = rule(5, "2026-12-21", null);

        assertThat(rule.dueOn(YearMonth.of(2026, 12))).isEmpty();
        assertThat(rule.dueOn(YearMonth.of(2027, 1))).contains(LocalDate.of(2027, 1, 5));
    }

    @Test
    void startAndEndAreInclusive() {
        var february = YearMonth.of(2027, 2);

        assertThat(rule(5, "2027-02-05", null).dueOn(february)).contains(LocalDate.of(2027, 2, 5));
        assertThat(rule(5, "2026-12-21", "2027-02-05").dueOn(february)).contains(LocalDate.of(2027, 2, 5));
        assertThat(rule(5, "2026-12-21", "2027-02-04").dueOn(february)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "5,2026-12-21,,true",
            "5,2026-12-05,2026-12-05,true",
            "5,2026-12-21,2027-01-05,true",
            "5,2026-12-21,2027-01-04,false",
            "15,2026-12-01,2026-12-14,false",
            "31,2027-02-01,2027-02-28,true" })
    void knowsWhetherAnyDueDateFallsBetweenStartAndEnd(int day, String startsOn, String endsOn, boolean expected) {
        assertThat(rule(day, startsOn, endsOn).hasDueDate()).isEqualTo(expected);
    }

    @Test
    void startsAtVersionZero() {
        assertThat(rule(5, "2026-12-01", null).getVersion()).isZero();
    }

    @Test
    void eachChangedValueIncrementsTheVersionOnce() {
        var housing = category(UUID.randomUUID(), "Moradia");
        var rule = new RecurringRule(UUID.randomUUID(), housing, "Aluguel", new BigDecimal("10"), 5, START, null);

        rule.update(category(UUID.randomUUID(), "Lazer"), "Aluguel", new BigDecimal("10"), 5, START, null);
        assertThat(rule.getVersion()).isEqualTo(1);
        rule.update(housing, "Aluguel", new BigDecimal("10"), 5, START, null);
        assertThat(rule.getVersion()).isEqualTo(2);
        rule.update(housing, "Aluguel novo", new BigDecimal("10"), 5, START, null);
        assertThat(rule.getVersion()).isEqualTo(3);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 5, START, null);
        assertThat(rule.getVersion()).isEqualTo(4);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 6, START, null);
        assertThat(rule.getVersion()).isEqualTo(5);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 6, START.plusMonths(1), null);
        assertThat(rule.getVersion()).isEqualTo(6);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 6, START.plusMonths(1), END);
        assertThat(rule.getVersion()).isEqualTo(7);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 6, START.plusMonths(1), END.plusDays(1));
        assertThat(rule.getVersion()).isEqualTo(8);
        rule.update(housing, "Aluguel novo", new BigDecimal("11"), 6, START.plusMonths(1), null);
        assertThat(rule.getVersion()).isEqualTo(9);
    }

    @Test
    void theSameValuesKeepTheVersion() {
        var id = UUID.randomUUID();
        var rule = new RecurringRule(UUID.randomUUID(), category(id, "Moradia"), "Aluguel", new BigDecimal("10"), 5,
                START, END);

        rule.update(category(id, "Moradia"), "Aluguel", new BigDecimal("10.0"), 5, START, END);

        assertThat(rule.getVersion()).isZero();
        assertThat(rule.getAmount()).isEqualByComparingTo("10.00");
    }

    /** {@code id} lets a test load the same category again, as a new request does. */
    private static Category category(UUID id, String name) {
        var category = new Category(UUID.randomUUID(), name, CategoryType.EXPENSE, "#112233");
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }

    private static RecurringRule rule(int dayOfMonth, String startsOn, String endsOn) {
        var userId = UUID.randomUUID();
        return new RecurringRule(userId, new Category(userId, "Moradia", CategoryType.EXPENSE, "#112233"), "Aluguel",
                new BigDecimal("10"), dayOfMonth, LocalDate.parse(startsOn),
                endsOn == null ? null : LocalDate.parse(endsOn));
    }
}
