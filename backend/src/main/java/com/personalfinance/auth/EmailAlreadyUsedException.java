package com.personalfinance.auth;

public class EmailAlreadyUsedException extends RuntimeException {

    public EmailAlreadyUsedException(Throwable cause) {
        super("Já existe uma conta com este e-mail.", cause);
    }
}
