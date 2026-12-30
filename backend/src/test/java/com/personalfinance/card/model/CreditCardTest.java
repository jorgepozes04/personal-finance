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
        assertThat(InvoiceDates.closingOn(31, month)).isEqualTo(expected);
    }

    @Test
    void closesOnTheClosingDayOfTheMonth() {
        assertThat(InvoiceDates.closingOn(25, YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2026, 12, 25));
    }

    @Test
    void dueFallsInTheFollowingMonthWhenTheDueDayIsBeforeTheClosingDay() {
        assertThat(InvoiceDates.dueOnAfterClosing(25, 5, LocalDate.of(2026, 12, 25)))
                .isEqualTo(LocalDate.of(2027, 1, 5));
    }

    @Test
    void dueFallsInTheSameMonthWhenTheDueDayIsAfterTheClosingDay() {
        assertThat(InvoiceDates.dueOnAfterClosing(3, 10, LocalDate.of(2027, 1, 3)))
                .isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void equalDaysGiveTheNextMonth() {
        assertThat(InvoiceDates.dueOnAfterClosing(10, 10, LocalDate.of(2027, 1, 10)))
                .isEqualTo(LocalDate.of(2027, 2, 10));
    }

    @Test
    void dueDayIsClampedInShortMonths() {
        assertThat(InvoiceDates.dueOnAfterClosing(25, 31, LocalDate.of(2027, 2, 25)))
                .isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(InvoiceDates.dueOnAfterClosing(31, 31, LocalDate.of(2027, 1, 31)))
                .isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(InvoiceDates.dueOnAfterClosing(31, 30, LocalDate.of(2027, 3, 31)))
                .isEqualTo(LocalDate.of(2027, 4, 30));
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
