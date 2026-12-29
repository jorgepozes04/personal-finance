package com.personalfinance.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.personalfinance.card.model.InstallmentPlan;

class DemoDataTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 15);

    @Test
    void coversTheCurrentMonthAndTheFiveBeforeIt() {
        var months = DemoData.plan(TODAY).transactions().stream().map(t -> YearMonth.from(t.dueOn())).distinct()
                .sorted().toList();

        assertThat(months).containsExactlyElementsOf(
                IntStream.range(0, 6).mapToObj(i -> YearMonth.of(2026, 8).plusMonths(i)).toList());
    }

    @Test
    void everyPastMonthHasSettledSalaryAndRent() {
        var transactions = DemoData.plan(TODAY).transactions();

        for (var month = YearMonth.of(2026, 8); month.isBefore(YearMonth.of(2027, 1)); month = month.plusMonths(1)) {
            var day5 = month.atDay(5);
            var day10 = month.atDay(10);
            assertThat(transactions).filteredOn(t -> t.category().equals("Salário") && t.dueOn().equals(day5))
                    .extracting(t -> t.amount(), t -> t.settledOn())
                    .containsExactly(tuple(new BigDecimal("6500.00"), day5));
            assertThat(transactions).filteredOn(t -> t.description().equals("Aluguel") && t.dueOn().equals(day10))
                    .extracting(t -> t.amount(), t -> t.category(), t -> t.settledOn())
                    .containsExactly(tuple(new BigDecimal("1800.00"), "Moradia", day10));
        }
    }

    @Test
    void theCurrentMonthLeavesSalaryAndRentToTheRules() {
        assertThat(DemoData.plan(TODAY).transactions())
                .filteredOn(t -> YearMonth.from(t.dueOn()).equals(YearMonth.of(2027, 1)))
                .isNotEmpty()
                .extracting(t -> t.description())
                .doesNotContain("Salário", "Aluguel");
    }

    @Test
    void rulesStartInTheCurrentMonth() {
        var start = LocalDate.of(2027, 1, 1);

        assertThat(DemoData.plan(TODAY).rules())
                .extracting(r -> r.description(), r -> r.amount(), r -> r.dayOfMonth(), r -> r.startsOn())
                .containsExactlyInAnyOrder(
                        tuple("Aluguel", new BigDecimal("1800.00"), 10, start),
                        tuple("Internet", new BigDecimal("119.90"), 15, start),
                        tuple("Streaming", new BigDecimal("39.90"), 20, start),
                        tuple("Salário", new BigDecimal("6500.00"), 5, start));
    }

    @Test
    void hasOneCardAndItsPurchases() {
        var plan = DemoData.plan(TODAY);

        assertThat(plan.card())
                .isEqualTo(new DemoData.PlannedCard("Cartão Roxo", new BigDecimal("8000.00"), 25, 5));
        assertThat(plan.purchases()).extracting(p -> p.description(), p -> p.amount(), p -> p.installmentCount())
                .contains(tuple("Notebook", new BigDecimal("4200.00"), 10),
                        tuple("Geladeira", new BigDecimal("600.00"), 3));
        assertThat(plan.purchases()).allSatisfy(p -> assertThat(p.purchasedOn()).isBeforeOrEqualTo(TODAY));
    }

    @ParameterizedTest
    @ValueSource(strings = { "2027-01-15", "2028-02-29", "2027-03-01", "2027-01-31", "2026-12-25" })
    void paysEveryClosedInvoiceOfThePastMonthsOnItsDueDate(String date) {
        var today = LocalDate.parse(date);
        var plan = DemoData.plan(today);

        var expected = plan.purchases().stream()
                .flatMap(p -> InstallmentPlan.of(p.amount(), p.installmentCount(), p.purchasedOn(), 25, 5).stream())
                .filter(i -> i.closingOn().isBefore(today) && i.dueMonth().isBefore(YearMonth.from(today)))
                .map(i -> new DemoData.PlannedPayment(i.dueMonth(), i.dueOn()))
                .distinct()
                .toList();

        assertThat(expected).isNotEmpty();
        assertThat(plan.payments()).containsExactlyInAnyOrderElementsOf(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = { "2027-01-15", "2028-02-29", "2027-03-01", "2027-01-01", "2027-01-31" })
    void nothingHappensAfterToday(String date) {
        var today = LocalDate.parse(date);
        var plan = DemoData.plan(today);

        assertThat(plan.purchases()).allSatisfy(p -> assertThat(p.purchasedOn()).isBeforeOrEqualTo(today));
        assertThat(plan.payments()).allSatisfy(p -> assertThat(p.paidOn()).isBeforeOrEqualTo(today));
        // Settled on the due date once it arrives, pending until then.
        assertThat(plan.transactions()).allSatisfy(
                t -> assertThat(t.settledOn()).isEqualTo(t.dueOn().isAfter(today) ? null : t.dueOn()));
    }
}
