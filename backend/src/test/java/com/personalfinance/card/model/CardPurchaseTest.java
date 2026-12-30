package com.personalfinance.card.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.personalfinance.category.model.Category;
import com.personalfinance.category.model.CategoryType;

class CardPurchaseTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID CARD = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2026, 12, 17);

    private final Category food = category(UUID.randomUUID(), "Alimentação");

    @Test
    void startsAtVersionZero() {
        assertThat(purchase().getVersion()).isZero();
    }

    @Test
    void eachChangedValueIncrementsTheVersionOnce() {
        var purchase = purchase();
        var other = UUID.randomUUID();

        purchase.update(other, food, "TV", new BigDecimal("300"), 3, DAY);
        assertThat(purchase.getVersion()).isEqualTo(1);
        purchase.update(other, category(UUID.randomUUID(), "Casa"), "TV", new BigDecimal("300"), 3, DAY);
        assertThat(purchase.getVersion()).isEqualTo(2);
        purchase.update(other, food, "TV", new BigDecimal("300"), 3, DAY);
        assertThat(purchase.getVersion()).isEqualTo(3);
        purchase.update(other, food, "TV nova", new BigDecimal("300"), 3, DAY);
        assertThat(purchase.getVersion()).isEqualTo(4);
        purchase.update(other, food, "TV nova", new BigDecimal("301"), 3, DAY);
        assertThat(purchase.getVersion()).isEqualTo(5);
        purchase.update(other, food, "TV nova", new BigDecimal("301"), 2, DAY);
        assertThat(purchase.getVersion()).isEqualTo(6);
        purchase.update(other, food, "TV nova", new BigDecimal("301"), 2, DAY.minusDays(1));
        assertThat(purchase.getVersion()).isEqualTo(7);
    }

    @Test
    void theSameValuesKeepTheVersion() {
        var purchase = purchase();

        purchase.update(CARD, category(food.getId(), "Alimentação"), "TV", new BigDecimal("300.0"), 3, DAY);

        assertThat(purchase.getVersion()).isZero();
        assertThat(purchase.getAmount()).isEqualByComparingTo("300.00");
    }

    private CardPurchase purchase() {
        return new CardPurchase(USER, CARD, food, "TV", new BigDecimal("300.00"), 3, DAY);
    }

    /** {@code id} lets a test load the same category again, as a new request does. */
    private static Category category(UUID id, String name) {
        var category = new Category(USER, name, CategoryType.EXPENSE, "#112233");
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }
}
