package com.personalfinance.auth;

import com.personalfinance.user.Emails;
import com.personalfinance.web.MaxUtf8Bytes;
import com.personalfinance.web.NoControlCharacters;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Informe seu nome.")
        @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres.")
        @NoControlCharacters
        String name,

        @NotBlank(message = "Informe um e-mail válido.")
        @Email(message = "Informe um e-mail válido.")
        @Size(max = 254, message = "Informe um e-mail válido.")
        String email,

        @NotNull(message = "A senha deve ter pelo menos 8 caracteres.")
        @Size(min = 8, message = "A senha deve ter pelo menos 8 caracteres.")
        @MaxUtf8Bytes(value = 72, message = "A senha é longa demais.")
        String password) {

    public RegisterRequest {
        name = name == null ? null : name.strip();
        email = Emails.normalize(email);
    }

    // The generated toString() would print the password, e.g. in web DEBUG logs.
    @Override
    public String toString() {
        return "RegisterRequest[name=" + name + ", email=" + email + "]";
    }
}
