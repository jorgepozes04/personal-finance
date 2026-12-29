package com.personalfinance.shared.exception;

/**
 * The edit was made from an older version of the record: someone changed it meanwhile. Answers 409 with the
 * {@code code} {@value #CODE}, so the screen can offer to load the current version.
 */
public class StaleVersionException extends ConflictException {

    public static final String CODE = "STALE_VERSION";
    public static final String MESSAGE =
            "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração.";

    public StaleVersionException() {
        super(MESSAGE);
    }

    /** Throws when the version the form sent is not the current one. */
    public static void check(long current, long sent) {
        if (current != sent) {
            throw new StaleVersionException();
        }
    }
}
