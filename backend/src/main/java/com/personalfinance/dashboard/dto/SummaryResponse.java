package com.personalfinance.dashboard.dto;

import java.time.YearMonth;

public record SummaryResponse(YearMonth month, Totals income, Totals expense, Totals result) {
}
