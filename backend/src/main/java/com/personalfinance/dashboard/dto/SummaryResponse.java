package com.personalfinance.dashboard.dto;

import java.time.YearMonth;

public record SummaryResponse(YearMonth month, TotalsResponse income, TotalsResponse expense, TotalsResponse result) {
}
