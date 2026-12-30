package com.personalfinance.category.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class CategoryTest {

    @Test
    void startsAtVersionZero() {
        assertThat(category().getVersion()).isZero();
    }

    @Test
    void eachChangedValueIncrementsTheVersionOnce() {
        var category = category();

        category.update("Casa", "#112233", false);
        assertThat(category.getVersion()).isEqualTo(1);
        category.update("Casa", "#445566", false);
        assertThat(category.getVersion()).isEqualTo(2);
        category.update("Casa", "#445566", true);
        assertThat(category.getVersion()).isEqualTo(3);
    }

    @Test
    void theSameValuesKeepTheVersion() {
        var category = category();

        category.update("Moradia", "#112233", false);

        assertThat(category.getVersion()).isZero();
    }

    private static Category category() {
        return new Category(UUID.randomUUID(), "Moradia", CategoryType.EXPENSE, "#112233");
    }
}
