package com.personalfinance.shared.exception;

/** The request conflicts with existing data. Answers 409 with {@code detail} as the message. */
public class ConflictException extends RuntimeException {

    public ConflictException(String detail) {
        super(detail);
    }

    public ConflictException(String detail, Throwable cause) {
        super(detail, cause);
    }
}
