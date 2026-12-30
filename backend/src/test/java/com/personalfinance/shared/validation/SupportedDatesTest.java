package com.personalfinance.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.YearMonth;

import org.junit.jupiter.api.Test;

import com.personalfinance.shared.exception.UnreadableRequestException;

class SupportedDatesTest {

    @Test
    void requireRefusesMonthsOutsideTheRange() {
        assertThatThrownBy(() -> SupportedDates.require(YearMonth.of(1999, 12)))
                .isInstanceOf(UnreadableRequestException.class);
        assertThat(SupportedDates.require(YearMonth.of(2000, 1))).isEqualTo(YearMonth.of(2000, 1));
        assertThat(SupportedDates.require(YearMonth.of(2100, 12))).isEqualTo(YearMonth.of(2100, 12));
        assertThatThrownBy(() -> SupportedDates.require(YearMonth.of(2101, 1)))
                .isInstanceOf(UnreadableRequestException.class);
    }
}
