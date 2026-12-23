package com.personalfinance.card.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits a purchase into installments and finds the invoice of each one (financial rules 2, 3, 4 and 6). Pure, so the
 * rules are tested apart from the database.
 */
public final class InstallmentPlan {

    public static final int MAX_INSTALLMENTS = 24;
    private static final BigDecimal CENT = new BigDecimal("0.01");

    /** {@code dueMonth} identifies the invoice: the month of the expense. */
    public record PlannedInstallment(int number, BigDecimal amount, YearMonth dueMonth, LocalDate closingOn,
            LocalDate dueOn) {
    }

    private InstallmentPlan() {
    }

    /** Whether the amount gives every installment at least R$ 0,01. */
    public static boolean hasAtLeastOneCentEach(BigDecimal amount, int count) {
        return amount.compareTo(CENT.multiply(BigDecimal.valueOf(count))) >= 0;
    }

    /**
     * The installments, by number. All of them have the same amount, except the first, which takes the cents left
     * over, so they always sum to the total. A purchase before the closing date of its month goes to the invoice that
     * closes that month; on that date or later, to the next one. Installment {@code n} goes {@code n - 1} months after
     * the first.
     *
     * @param amount positive, with at most two decimals, and at least one cent per installment
     * @param count from 1 to 24
     */
    public static List<PlannedInstallment> of(BigDecimal amount, int count, LocalDate purchasedOn, int closingDay,
            int dueDay) {
        if (count < 1 || count > MAX_INSTALLMENTS || !hasAtLeastOneCentEach(amount, count)) {
            throw new IllegalArgumentException("Cannot split " + amount + " in " + count + " installments");
        }
        var total = amount.setScale(2);
        var each = total.divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
        var first = total.subtract(each.multiply(BigDecimal.valueOf(count - 1)));

        var firstClosingMonth = YearMonth.from(purchasedOn);
        if (!purchasedOn.isBefore(InvoiceDates.closingOn(closingDay, firstClosingMonth))) {
            firstClosingMonth = firstClosingMonth.plusMonths(1);
        }

        var plan = new ArrayList<PlannedInstallment>(count);
        for (var number = 1; number <= count; number++) {
            var closingOn = InvoiceDates.closingOn(closingDay, firstClosingMonth.plusMonths(number - 1));
            var dueOn = InvoiceDates.dueOnAfterClosing(closingDay, dueDay, closingOn);
            plan.add(new PlannedInstallment(number, number == 1 ? first : each, YearMonth.from(dueOn), closingOn,
                    dueOn));
        }
        return List.copyOf(plan);
    }

    /**
     * The same installments, each in the invoice that closes one month later, with the dates given by the days. Used
     * when the first invoice of the plan exists and its stored closing is not after the purchase: it was created with
     * other days, and by rule 3 the purchase belongs to the next one.
     */
    public static List<PlannedInstallment> oneMonthLater(List<PlannedInstallment> plan, int closingDay, int dueDay) {
        return plan.stream().map(p -> {
            var closingOn = InvoiceDates.closingOn(closingDay, YearMonth.from(p.closingOn()).plusMonths(1));
            var dueOn = InvoiceDates.dueOnAfterClosing(closingDay, dueDay, closingOn);
            return new PlannedInstallment(p.number(), p.amount(), YearMonth.from(dueOn), closingOn, dueOn);
        }).toList();
    }
}
