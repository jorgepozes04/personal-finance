package com.personalfinance.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

class RegisterRequestTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void descriptionDoesNotContainPassword() {
        var request = new RegisterRequest("Ana", "ana@example.com", "senha-secreta");

        assertThat(request.toString()).doesNotContain("senha-secreta");
    }

    @Test
    void acceptsAnOrdinaryPassword() {
        assertThat(passwordErrors(new RegisterRequest("Ana", "ana@example.com", " senha com espaços "))).isEmpty();
    }

    @Test
    void refusesAPasswordOfOnlySpaces() {
        assertThat(passwordErrors(new RegisterRequest("Ana", "ana@example.com", "    \t   ")))
                .containsExactly("A senha não pode ter só espaços.");
    }

    @Test
    void aShortPasswordOfSpacesOnlyReportsTheLength() {
        assertThat(passwordErrors(new RegisterRequest("Ana", "ana@example.com", "   ")))
                .containsExactly("A senha deve ter pelo menos 8 caracteres.");
    }

    @Test
    void refusesThePasswordEqualToTheEmailIgnoringCase() {
        assertThat(passwordErrors(new RegisterRequest("Ana", "Ana.Silva@Example.com", " ANA.SILVA@example.COM")))
                .containsExactly("A senha não pode ser igual ao e-mail.");
    }

    private static List<String> passwordErrors(RegisterRequest request) {
        return FACTORY.getValidator().validate(request).stream()
                .filter(violation -> violation.getPropertyPath().toString().equals("password"))
                .map(ConstraintViolation::getMessage)
                .toList();
    }
}
