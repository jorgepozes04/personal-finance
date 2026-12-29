package com.personalfinance.card.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CreditCardTest {

    @ParameterizedTest
    @CsvSource({ "2027-02,2027-02-28", "2028-02,2028-02-29", "2027-03,2027-03-31", "2027-04,2027-04-30" })
    void closingDay31IsTheLastDayOfShortMonthsOnly(YearMonth month, LocalDate expected) {
        assertThat(card(31, 5).closingOn(month)).isEqualTo(expected);
    }

    @Test
    void closesOnTheClosingDayOfTheMonth() {
        assertThat(card(25, 5).closingOn(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2026, 12, 25));
    }

    @Test
    void dueFallsInTheFollowingMonthWhenTheDueDayIsBeforeTheClosingDay() {
        assertThat(card(25, 5).dueOnAfterClosing(LocalDate.of(2026, 12, 25))).isEqualTo(LocalDate.of(2027, 1, 5));
    }

    @Test
    void dueFallsInTheSameMonthWhenTheDueDayIsAfterTheClosingDay() {
        assertThat(card(3, 10).dueOnAfterClosing(LocalDate.of(2027, 1, 3))).isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void equalDaysGiveTheNextMonth() {
        assertThat(card(10, 10).dueOnAfterClosing(LocalDate.of(2027, 1, 10))).isEqualTo(LocalDate.of(2027, 2, 10));
    }

    @Test
    void dueDayIsClampedInShortMonths() {
        assertThat(card(25, 31).dueOnAfterClosing(LocalDate.of(2027, 2, 25))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(card(31, 31).dueOnAfterClosing(LocalDate.of(2027, 1, 31))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(card(31, 30).dueOnAfterClosing(LocalDate.of(2027, 3, 31))).isEqualTo(LocalDate.of(2027, 4, 30));
    }

    @Test
    void staticDateMathMatchesTheInstanceMethods() {
        assertThat(InvoiceDates.closingOn(31, YearMonth.of(2027, 2))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(InvoiceDates.dueOnAfterClosing(25, 5, LocalDate.of(2026, 12, 25)))
                .isEqualTo(LocalDate.of(2027, 1, 5));
    }

    @Test
    void startsAtVersionZero() {
        assertThat(card(25, 5).getVersion()).isZero();
    }

    @Test
    void eachChangedValueIncrementsTheVersionOnce() {
        var card = card(25, 5);

        card.update("Outro", new BigDecimal("1000"), 25, 5, false);
        assertThat(card.getVersion()).isEqualTo(1);
        card.update("Outro", new BigDecimal("2000"), 25, 5, false);
        assertThat(card.getVersion()).isEqualTo(2);
        card.update("Outro", new BigDecimal("2000"), 24, 5, false);
        assertThat(card.getVersion()).isEqualTo(3);
        card.update("Outro", new BigDecimal("2000"), 24, 6, false);
        assertThat(card.getVersion()).isEqualTo(4);
        card.update("Outro", new BigDecimal("2000"), 24, 6, true);
        assertThat(card.getVersion()).isEqualTo(5);
    }

    @Test
    void theSameValuesKeepTheVersion() {
        var card = card(25, 5);

        card.update("Cartão", new BigDecimal("1000"), 25, 5, false);

        assertThat(card.getVersion()).isZero();
    }

    private static CreditCard card(int closingDay, int dueDay) {
        return new CreditCard(UUID.randomUUID(), "Cartão", new BigDecimal("1000.00"), closingDay, dueDay);
    }
}
