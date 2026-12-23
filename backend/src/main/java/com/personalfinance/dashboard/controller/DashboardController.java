package com.personalfinance.dashboard.controller;

import java.time.YearMonth;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.dashboard.dto.AgendaResponse;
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
        if (!SupportedDates.contains(month) || !SupportedDates.contains(month.atEndOfMonth())) {
            throw new UnreadableRequestException();
        }
        return service.summary(user.id(), month);
    }

    /** Overdue and upcoming items as of today, and what future invoices already commit. */
    @GetMapping("/agenda")
    public AgendaResponse getAgenda(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.agenda(user.id());
    }
}
