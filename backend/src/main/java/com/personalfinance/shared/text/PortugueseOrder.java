package com.personalfinance.shared.text;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

/** Alphabetical order as Portuguese readers expect it. The database does not order accents. */
public final class PortugueseOrder {

    private PortugueseOrder() {
    }

    /** Ignores case but not accents. Each call has its own {@link Collator}, so threads never share one. */
    public static Comparator<String> ignoringCase() {
        var collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(Collator.SECONDARY);
        return collator::compare;
    }
}
