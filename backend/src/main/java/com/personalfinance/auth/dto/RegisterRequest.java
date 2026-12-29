package com.personalfinance.auth.dto;

import jakarta.validation.GroupSequence;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.personalfinance.shared.validation.MaxUtf8Bytes;
import com.personalfinance.shared.validation.NoControlCharacters;
import com.personalfinance.user.model.Emails;

// The password rules run only once every field rule passes, so a password never gets two messages.
@GroupSequence({ RegisterRequest.class, NonTrivialPassword.AfterFields.class })
@NonTrivialPassword(groups = NonTrivialPassword.AfterFields.class)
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
