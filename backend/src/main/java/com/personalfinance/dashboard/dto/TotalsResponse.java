package com.personalfinance.dashboard.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonFormat;

/** What is planned for a month and what is already done (settled or paid). */
public record TotalsResponse(
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal expected,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal realized) {

    public static final TotalsResponse ZERO = new TotalsResponse(new BigDecimal("0.00"), new BigDecimal("0.00"));
}
