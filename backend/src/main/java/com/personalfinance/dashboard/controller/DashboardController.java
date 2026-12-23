package com.personalfinance.dashboard.controller;

import java.time.YearMonth;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.dashboard.dto.AgendaResponse;
import com.personalfinance.dashboard.dto.CategoryExpenseResponse;
import com.personalfinance.dashboard.dto.EvolutionMonthResponse;
import com.personalfinance.dashboard.dto.SummaryResponse;
import com.personalfinance.dashboard.service.DashboardService;
import com.personalfinance.shared.exception.UnreadableRequestException;
import com.personalfinance.shared.validation.SupportedDates;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    /** {@code month} is {@code yyyy-MM}. */
    @GetMapping("/summary")
    public SummaryResponse getSummary(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam YearMonth month) {
        return service.summary(user.id(), supported(month));
    }

    /** The {@link DashboardService#EVOLUTION_MONTHS} months ending at {@code month} ({@code yyyy-MM}), oldest first. */
    @GetMapping("/evolution")
    public List<EvolutionMonthResponse> getEvolution(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam YearMonth month) {
        return service.evolution(user.id(), supported(month));
    }

    /** What {@code month} ({@code yyyy-MM}) spends in each category, the biggest first. */
    @GetMapping("/categories")
    public List<CategoryExpenseResponse> getCategories(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam YearMonth month) {
        return service.categories(user.id(), supported(month));
    }

    /** Overdue and upcoming items as of today, and what future invoices already commit. */
    @GetMapping("/agenda")
    public AgendaResponse getAgenda(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.agenda(user.id());
    }

    private static YearMonth supported(YearMonth month) {
        if (!SupportedDates.contains(month) || !SupportedDates.contains(month.atEndOfMonth())) {
            throw new UnreadableRequestException();
        }
        return month;
    }
}
