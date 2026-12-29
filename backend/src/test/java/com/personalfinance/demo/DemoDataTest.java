package com.personalfinance.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.repository.CategoryRepository;
import com.personalfinance.category.service.InitialCategories;

class DemoDataTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 15);

    @Test
    void coversTheCurrentMonthAndTheElevenBeforeIt() {
        var months = DemoData.plan(TODAY).transactions().stream().map(t -> YearMonth.from(t.dueOn())).distinct()
                .sorted().toList();

        assertThat(months).containsExactlyElementsOf(
                IntStream.range(0, 12).mapToObj(i -> YearMonth.of(2026, 2).plusMonths(i)).toList());
    }

    @Test
    void everyPastMonthHasSettledSalaryAndRent() {
        var transactions = DemoData.plan(TODAY).transactions();

        for (var month = YearMonth.of(2026, 2); month.isBefore(YearMonth.of(2027, 1)); month = month.plusMonths(1)) {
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

    @Test
    void paysEveryInvoiceAlreadyDueOnItsDueDate() {
        assertThat(DemoData.plan(TODAY).payments()).containsExactly(
                payment("2026-03-05"), payment("2026-04-05"), payment("2026-05-05"), payment("2026-06-05"),
                payment("2026-07-05"), payment("2026-08-05"), payment("2026-09-05"), payment("2026-10-05"),
                payment("2026-11-05"), payment("2026-12-05"),
                payment("2027-01-05"));
    }

    @Test
    void anInvoiceDueTodayStaysUnpaid() {
        assertThat(DemoData.plan(LocalDate.of(2027, 1, 5)).payments()).extracting(p -> p.paidOn())
                .last().isEqualTo(LocalDate.of(2026, 12, 5));
    }

    @ParameterizedTest
    @ValueSource(strings = { "2027-01-15", "2027-01-29", "2026-12-30" })
    void twoExpensesAreAlwaysComingUp(String date) {
        var today = LocalDate.parse(date);

        assertThat(DemoData.plan(today).transactions()).filteredOn(t -> t.description().equals("Conta de água")
                || t.description().equals("Seguro do carro"))
                .extracting(t -> t.description(), t -> t.amount(), t -> t.dueOn(), t -> t.category(),
                        t -> t.settledOn())
                .containsExactly(
                        tuple("Conta de água", new BigDecimal("95.00"), today.plusDays(2), "Moradia", null),
                        tuple("Seguro do carro", new BigDecimal("240.00"), today.plusDays(5), "Transporte", null));
    }

    /** The loader looks categories up by name, so a renamed one must fail here and not at the API start. */
    @Test
    @SuppressWarnings("unchecked")
    void usesOnlyInitialCategories() {
        var repository = mock(CategoryRepository.class);
        new InitialCategories(repository).createFor(UUID.randomUUID());
        ArgumentCaptor<List<Category>> saved = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        var plan = DemoData.plan(TODAY);

        var used = Stream.of(plan.transactions().stream().map(t -> t.category()),
                plan.rules().stream().map(r -> r.category()),
                plan.purchases().stream().map(p -> p.category())).flatMap(names -> names);

        assertThat(used).isSubsetOf(saved.getValue().stream().map(Category::getName).toList());
    }

    private static DemoData.PlannedPayment payment(String dueOn) {
        var date = LocalDate.parse(dueOn);
        return new DemoData.PlannedPayment(YearMonth.from(date), date);
    }

    @ParameterizedTest
    @ValueSource(strings = { "2027-01-15", "2028-02-29", "2027-03-01", "2027-01-01", "2027-01-08", "2027-01-31", "2027-01-29" })
    void nothingHappensAfterToday(String date) {
        var today = LocalDate.parse(date);
        var plan = DemoData.plan(today);

        assertThat(plan.purchases()).allSatisfy(p -> assertThat(p.purchasedOn()).isBeforeOrEqualTo(today));
        assertThat(plan.payments()).allSatisfy(p -> assertThat(p.paidOn()).isBeforeOrEqualTo(today));
        // Settled on the due date once it has passed; pending if due today or later.
        assertThat(plan.transactions()).allSatisfy(
                t -> assertThat(t.settledOn()).isEqualTo(t.dueOn().isBefore(today) ? t.dueOn() : null));
    }
}
