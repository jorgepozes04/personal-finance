package com.personalfinance.auth.exception;

import com.personalfinance.shared.exception.ConflictException;

public class EmailAlreadyUsedException extends ConflictException {

    public EmailAlreadyUsedException(Throwable cause) {
        super("Já existe uma conta com este e-mail.", cause);
    }
}
