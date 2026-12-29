package com.personalfinance.shared.exception;

/** Someone else changed the data while the request was saving. Answers 409, and trying again works. */
public class ConcurrentChangeException extends ConflictException {

    public ConcurrentChangeException() {
        super("Os dados mudaram enquanto você salvava. Tente de novo.");
    }
}
