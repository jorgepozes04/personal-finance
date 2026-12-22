package com.personalfinance.card.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.personalfinance.card.model.InstallmentPlan.PlannedInstallment;

class InstallmentPlanTest {

    private static final LocalDate DECEMBER_17 = LocalDate.of(2026, 12, 17);

    @Test
    void remainingCentsGoToTheFirstInstallment() {
        assertThat(amounts(plan("100.00", 3))).containsExactly("33.34", "33.33", "33.33");
        assertThat(amounts(plan("0.05", 3))).containsExactly("0.03", "0.01", "0.01");
    }

    @Test
    void installmentsAlwaysSumToTheTotal() {
        assertThat(sum(plan("1000.00", 7))).isEqualByComparingTo("1000.00");
        assertThat(amounts(plan("600.00", 3))).containsExactly("200.00", "200.00", "200.00");
        assertThat(sum(plan("600.00", 3))).isEqualByComparingTo("600.00");
        assertThat(sum(plan("9999999999.99", 24))).isEqualByComparingTo("9999999999.99");
    }

    @Test
    void amountsHaveTwoDecimalsEvenWhenTheTotalHasNone() {
        assertThat(amounts(plan("100", 1))).containsExactly("100.00");
    }

    @Test
    void numbersStartAtOne() {
        assertThat(plan("10.00", 3)).extracting(PlannedInstallment::number).containsExactly(1, 2, 3);
    }

    @Test
    void purchaseBeforeTheClosingDayGoesToTheCurrentInvoice() {
        var first = InstallmentPlan.of(new BigDecimal("10.00"), 1, DECEMBER_17, 25, 5).getFirst();

        assertThat(first.closingOn()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(first.dueOn()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(first.dueMonth()).isEqualTo(YearMonth.of(2027, 1));
    }

    @Test
    void purchaseOnTheClosingDayGoesToTheNextInvoice() {
        var first = InstallmentPlan.of(new BigDecimal("10.00"), 1, LocalDate.of(2026, 12, 25), 25, 5).getFirst();

        assertThat(first.closingOn()).isEqualTo(LocalDate.of(2027, 1, 25));
        assertThat(first.dueOn()).isEqualTo(LocalDate.of(2027, 2, 5));
        assertThat(first.dueMonth()).isEqualTo(YearMonth.of(2027, 2));
    }

    @Test
    void closingDay31IsTheLastDayOfShortMonths() {
        var beforeClosing = InstallmentPlan.of(new BigDecimal("10.00"), 1, LocalDate.of(2027, 1, 30), 31, 5).getFirst();
        var onClosing = InstallmentPlan.of(new BigDecimal("10.00"), 1, LocalDate.of(2027, 1, 31), 31, 5).getFirst();

        assertThat(beforeClosing.closingOn()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(onClosing.closingOn()).isEqualTo(LocalDate.of(2027, 2, 28));
    }

    @Test
    void purchaseAfterTheClosingDayClosesNextMonthAndIsDueInTheSameMonthWhenTheDueDayIsLater() {
        var first = InstallmentPlan.of(new BigDecimal("10.00"), 1, DECEMBER_17, 3, 10).getFirst();

        assertThat(first.closingOn()).isEqualTo(LocalDate.of(2027, 1, 3));
        assertThat(first.dueOn()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(first.dueMonth()).isEqualTo(YearMonth.of(2027, 1));
    }

    @Test
    void twelveInstallmentsFromDecember17AreDueFromJanuaryToDecember() {
        var plan = InstallmentPlan.of(new BigDecimal("1200.00"), 12, DECEMBER_17, 25, 5);

        assertThat(plan).extracting(PlannedInstallment::dueMonth)
                .containsExactlyElementsOf(IntStream.rangeClosed(1, 12).mapToObj(m -> YearMonth.of(2027, m)).toList());
        assertThat(plan.getLast().dueOn()).isEqualTo(LocalDate.of(2027, 12, 5));
        assertThat(plan.getLast().closingOn()).isEqualTo(LocalDate.of(2027, 11, 25));
    }

    @Test
    void dueDay31InFebruaryIsTheLastDay() {
        var first = InstallmentPlan.of(new BigDecimal("10.00"), 1, LocalDate.of(2027, 1, 15), 10, 31).getFirst();

        assertThat(first.closingOn()).isEqualTo(LocalDate.of(2027, 2, 10));
        assertThat(first.dueOn()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(first.dueMonth()).isEqualTo(YearMonth.of(2027, 2));
    }

    @Test
    void inShortMonthsAnInvoiceMayBeDueOnItsClosingDayAndDueMonthsStayDistinct() {
        var plan = InstallmentPlan.of(new BigDecimal("120.00"), 12, LocalDate.of(2027, 4, 10), 30, 31);

        assertThat(plan.getFirst().closingOn()).isEqualTo(LocalDate.of(2027, 4, 30));
        assertThat(plan.getFirst().dueOn()).isEqualTo(LocalDate.of(2027, 4, 30));
        assertThat(plan).extracting(PlannedInstallment::dueMonth).containsExactlyElementsOf(
                IntStream.range(0, 12).mapToObj(m -> YearMonth.of(2027, 4).plusMonths(m)).toList());
        assertThat(plan).allMatch(p -> !p.closingOn().isAfter(p.dueOn()));
    }

    @Test
    void laterInstallmentsKeepTheClampingOfEachMonth() {
        var plan = InstallmentPlan.of(new BigDecimal("30.00"), 3, LocalDate.of(2027, 1, 5), 31, 5);

        assertThat(plan).extracting(PlannedInstallment::closingOn).containsExactly(LocalDate.of(2027, 1, 31),
                LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31));
        assertThat(plan).extracting(PlannedInstallment::dueOn).containsExactly(LocalDate.of(2027, 2, 5),
                LocalDate.of(2027, 3, 5), LocalDate.of(2027, 4, 5));
    }

    @Test
    void refusesFewerThanOneCentPerInstallmentAndCountsOutsideOneTo24() {
        assertThatThrownBy(() -> plan("0.02", 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plan("10.00", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plan("10.00", 25)).isInstanceOf(IllegalArgumentException.class);
        assertThat(amounts(plan("0.03", 3))).containsExactly("0.01", "0.01", "0.01");
    }

    @Test
    void knowsWhetherEachInstallmentHasAtLeastOneCent() {
        assertThat(InstallmentPlan.hasAtLeastOneCentEach(new BigDecimal("0.24"), 24)).isTrue();
        assertThat(InstallmentPlan.hasAtLeastOneCentEach(new BigDecimal("0.23"), 24)).isFalse();
    }

    @Test
    void oneMonthLaterMovesEveryInstallmentAndRecomputesTheDatesWithTheDays() {
        var later = InstallmentPlan.oneMonthLater(
                InstallmentPlan.of(new BigDecimal("100.00"), 2, LocalDate.of(2026, 12, 29), 31, 10), 31, 10);

        assertThat(later).extracting(PlannedInstallment::number).containsExactly(1, 2);
        assertThat(amounts(later)).containsExactly("50.00", "50.00");
        assertThat(later).extracting(PlannedInstallment::closingOn).containsExactly(LocalDate.of(2027, 1, 31),
                LocalDate.of(2027, 2, 28));
        assertThat(later).extracting(PlannedInstallment::dueOn).containsExactly(LocalDate.of(2027, 2, 10),
                LocalDate.of(2027, 3, 10));
        assertThat(later).extracting(PlannedInstallment::dueMonth).containsExactly(YearMonth.of(2027, 2),
                YearMonth.of(2027, 3));
    }

    private static List<PlannedInstallment> plan(String amount, int count) {
        return InstallmentPlan.of(new BigDecimal(amount), count, DECEMBER_17, 25, 5);
    }

    private static List<String> amounts(List<PlannedInstallment> plan) {
        return plan.stream().map(p -> p.amount().toPlainString()).toList();
    }

    private static BigDecimal sum(List<PlannedInstallment> plan) {
        return plan.stream().map(PlannedInstallment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
