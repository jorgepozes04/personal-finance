package com.personalfinance.dashboard.dto;

import java.math.BigDecimal;
import java.time.YearMonth;

import com.fasterxml.jackson.annotation.JsonFormat;

/** Income, expense and result (income minus expense) of the entries due in one month, planned and done alike. */
public record EvolutionMonthResponse(
        YearMonth month,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal income,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal expense,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal result) {
}
