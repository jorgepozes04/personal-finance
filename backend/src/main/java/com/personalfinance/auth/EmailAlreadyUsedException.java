package com.personalfinance.auth;

import com.personalfinance.web.ConflictException;

public class EmailAlreadyUsedException extends ConflictException {

    public EmailAlreadyUsedException(Throwable cause) {
        super("Já existe uma conta com este e-mail.", cause);
    }
}
