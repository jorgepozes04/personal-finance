package com.personalfinance.demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import com.personalfinance.card.model.InstallmentPlan;

/**
 * The fictitious content of the demo account, relative to the day it is loaded: the current month and the eleven before
 * it, and two expenses in the next days. What is due before that day is settled or paid on its due date; the rest stays
 * pending. Pure, so it is tested apart from the database. Categories are the initial ones, by name.
 */
public final class DemoData {

    public static final String EMAIL = "demo@example.com";
    /** Public on purpose: it opens only fictitious data. */
    public static final String PASSWORD = "demonstracao";
    public static final String NAME = "Conta de demonstração";

    private static final int PAST_MONTHS = 11;
    private static final PlannedCard CARD = new PlannedCard("Cartão Roxo", new BigDecimal("8000.00"), 25, 5);

    /** Plain transactions of every month. The amounts repeat in turn, from the oldest month, so the charts vary. */
    private static final List<Monthly> MONTHLY = List.of(
            new Monthly("Supermercado", "Alimentação", 8, "820.40", "905.15", "776.90", "861.30", "1040.75", "889.60"),
            new Monthly("Combustível", "Transporte", 14, "260.00", "310.50", "245.80", "298.00", "335.20", "280.00"),
            new Monthly("Conta de luz", "Moradia", 18, "172.35", "158.90", "149.10", "163.45", "190.80", "214.25"),
            new Monthly("Cinema e jantar", "Lazer", 22, "145.00", "210.00", "98.50", "187.90", "265.00", "172.00"),
            new Monthly("Farmácia", "Saúde", 12, "64.90", "112.30", "48.75", "95.00", "77.60", "83.20"),
            new Monthly("Presentes e imprevistos", "Outras despesas", 26, "90.00", "55.00", "230.00", "70.00",
                    "310.00", "120.00"));

    private DemoData() {
    }

    /** {@code settledOn} is null while pending. */
    public record PlannedTransaction(String description, BigDecimal amount, LocalDate dueOn, String category,
            LocalDate settledOn) {
    }

    public record PlannedRule(String description, BigDecimal amount, int dayOfMonth, String category,
            LocalDate startsOn) {
    }

    public record PlannedCard(String name, BigDecimal limit, int closingDay, int dueDay) {
    }

    public record PlannedPurchase(String description, BigDecimal amount, int installmentCount, LocalDate purchasedOn,
            String category) {
    }

    /** The payment of the card's invoice due in the month. */
    public record PlannedPayment(YearMonth dueMonth, LocalDate paidOn) {
    }

    public record Plan(List<PlannedTransaction> transactions, List<PlannedRule> rules, PlannedCard card,
            List<PlannedPurchase> purchases, List<PlannedPayment> payments) {
    }

    private record Monthly(String description, String category, int day, String... amounts) {
    }

    public static Plan plan(LocalDate today) {
        var purchases = purchases(today);
        return new Plan(transactions(today), rules(today), CARD, purchases, payments(today, purchases));
    }

    /** Past months have their salary and rent here; from the current month on, the rules create them. */
    private static List<PlannedTransaction> transactions(LocalDate today) {
        var current = YearMonth.from(today);
        var transactions = new ArrayList<PlannedTransaction>();
        for (var i = 0; i <= PAST_MONTHS; i++) {
            var month = current.minusMonths(PAST_MONTHS - i);
            if (month.isBefore(current)) {
                transactions.add(transaction("Salário", "6500.00", month.atDay(5), "Salário", today));
                transactions.add(transaction("Aluguel", "1800.00", month.atDay(10), "Moradia", today));
            }
            for (var monthly : MONTHLY) {
                var amount = monthly.amounts()[i % monthly.amounts().length];
                transactions.add(transaction(monthly.description(), amount, month.atDay(monthly.day()),
                        monthly.category(), today));
            }
        }
        // Always pending and within seven days, so the home page has something coming up on any day.
        transactions.add(transaction("Conta de água", "95.00", today.plusDays(2), "Moradia", today));
        transactions.add(transaction("Seguro do carro", "240.00", today.plusDays(5), "Transporte", today));
        return List.copyOf(transactions);
    }

    private static PlannedTransaction transaction(String description, String amount, LocalDate dueOn, String category,
            LocalDate today) {
        return new PlannedTransaction(description, new BigDecimal(amount), dueOn, category,
                dueOn.isBefore(today) ? dueOn : null);
    }

    private static List<PlannedRule> rules(LocalDate today) {
        var start = today.withDayOfMonth(1);
        return List.of(
                new PlannedRule("Salário", new BigDecimal("6500.00"), 5, "Salário", start),
                new PlannedRule("Aluguel", new BigDecimal("1800.00"), 10, "Moradia", start),
                new PlannedRule("Internet", new BigDecimal("119.90"), 15, "Moradia", start),
                new PlannedRule("Streaming", new BigDecimal("39.90"), 20, "Lazer", start));
    }

    private static List<PlannedPurchase> purchases(LocalDate today) {
        var current = YearMonth.from(today);
        var purchases = new ArrayList<PlannedPurchase>();
        purchases.add(purchase("Notebook", "4200.00", 10, current.minusMonths(4).atDay(8), "Outras despesas"));
        purchases.add(purchase("Geladeira", "600.00", 3, current.minusMonths(2).atDay(12), "Moradia"));
        purchases.add(purchase("Tênis", "349.90", 2, current.minusMonths(1).atDay(19), "Outras despesas"));
        for (var month = current.minusMonths(PAST_MONTHS); !month.isAfter(current); month = month.plusMonths(1)) {
            var day = month.atDay(3);
            if (!day.isAfter(today)) {
                purchases.add(purchase("Restaurante", "128.50", 1, day, "Alimentação"));
            }
        }
        return List.copyOf(purchases);
    }

    private static PlannedPurchase purchase(String description, String amount, int installmentCount,
            LocalDate purchasedOn, String category) {
        return new PlannedPurchase(description, new BigDecimal(amount), installmentCount, purchasedOn, category);
    }

    /** Every invoice due before today is paid on its due date; it has closed by then. */
    private static List<PlannedPayment> payments(LocalDate today, List<PlannedPurchase> purchases) {
        var dueDates = new TreeMap<YearMonth, LocalDate>();
        for (var purchase : purchases) {
            for (var installment : InstallmentPlan.of(purchase.amount(), purchase.installmentCount(),
                    purchase.purchasedOn(), CARD.closingDay(), CARD.dueDay())) {
                if (installment.dueOn().isBefore(today)) {
                    dueDates.put(installment.dueMonth(), installment.dueOn());
                }
            }
        }
        return dueDates.entrySet().stream().map(e -> new PlannedPayment(e.getKey(), e.getValue())).toList();
    }
}
