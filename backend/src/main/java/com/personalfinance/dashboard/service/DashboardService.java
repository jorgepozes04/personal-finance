package com.personalfinance.dashboard.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.category.model.CategoryType;
import com.personalfinance.dashboard.dto.AgendaResponse;
import com.personalfinance.dashboard.dto.CategoryExpenseResponse;
import com.personalfinance.dashboard.dto.EvolutionMonthResponse;
import com.personalfinance.dashboard.dto.SummaryResponse;
import com.personalfinance.dashboard.dto.TotalsResponse;
import com.personalfinance.dashboard.repository.DashboardRepository;

/** Reads only: the sums are made by the database (ADR 0008). */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    /** How many days ahead, today included in the first, the agenda looks for upcoming due dates. */
    public static final int UPCOMING_DAYS = 7;

    /** How many months the evolution shows, the chosen one included. */
    public static final int EVOLUTION_MONTHS = 12;

    private final DashboardRepository repository;
    private final Clock clock;

    public DashboardService(DashboardRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public SummaryResponse summary(UUID userId, YearMonth month) {
        var totals = repository.totals(userId, month.atDay(1), month.plusMonths(1).atDay(1));
        var income = totals.getOrDefault(CategoryType.INCOME, TotalsResponse.ZERO);
        var expense = totals.getOrDefault(CategoryType.EXPENSE, TotalsResponse.ZERO);
        var result = new TotalsResponse(income.expected().subtract(expense.expected()),
                income.realized().subtract(expense.realized()));
        return new SummaryResponse(month, income, expense, result);
    }

    public AgendaResponse agenda(UUID userId) {
        var today = LocalDate.now(clock);
        return new AgendaResponse(repository.pendingBefore(userId, today),
                repository.pendingBetween(userId, today, today.plusDays(UPCOMING_DAYS)),
                repository.committedFrom(userId, YearMonth.from(today).plusMonths(1).atDay(1)));
    }

    public List<EvolutionMonthResponse> evolution(UUID userId, YearMonth month) {
        return repository.evolution(userId, month.minusMonths(EVOLUTION_MONTHS - 1).atDay(1), month.atDay(1));
    }

    public List<CategoryExpenseResponse> categories(UUID userId, YearMonth month) {
        return repository.expensesByCategory(userId, month.atDay(1), month.plusMonths(1).atDay(1));
    }
}
