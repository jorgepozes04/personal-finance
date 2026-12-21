package com.personalfinance.recurrence.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

class RecurringRuleTest {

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

    private static RecurringRule rule(int dayOfMonth, String startsOn, String endsOn) {
        var userId = UUID.randomUUID();
        return new RecurringRule(userId, new Category(userId, "Moradia", CategoryType.EXPENSE, "#112233"), "Aluguel",
                new BigDecimal("10"), dayOfMonth, LocalDate.parse(startsOn),
                endsOn == null ? null : LocalDate.parse(endsOn));
    }
}
