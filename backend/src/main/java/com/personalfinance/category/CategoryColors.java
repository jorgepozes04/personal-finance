package com.personalfinance.category;

import java.util.Locale;

final class CategoryColors {

    static final String PATTERN = "#[0-9a-fA-F]{6}";

    private CategoryColors() {
    }

    /** Stored in lowercase. Invalid values are kept as they are for validation to report. */
    static String normalize(String color) {
        return color == null ? null : color.toLowerCase(Locale.ROOT);
    }
}
