package com.personalfinance.shared.exception;

/** A rule that bean validation cannot express failed. Answers 400 with the same {@code errors} shape as validation. */
public class InvalidFieldException extends RuntimeException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
