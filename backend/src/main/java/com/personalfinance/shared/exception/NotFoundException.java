package com.personalfinance.shared.exception;

/** The resource does not exist, or belongs to someone else. Answers 404 with {@code detail} as the message. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String detail) {
        super(detail);
    }
}
