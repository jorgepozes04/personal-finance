package com.personalfinance.dashboard.dto;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonFormat;

/** {@code committed} is what unpaid invoices due after the current month will take. */
public record AgendaResponse(
        List<AgendaItemResponse> overdue,
        List<AgendaItemResponse> upcoming,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal committed) {
}
