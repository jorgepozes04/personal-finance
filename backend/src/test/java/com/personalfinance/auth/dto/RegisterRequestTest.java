package com.personalfinance.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RegisterRequestTest {

    @Test
    void descriptionDoesNotContainPassword() {
        var request = new RegisterRequest("Ana", "ana@example.com", "senha-secreta");

        assertThat(request.toString()).doesNotContain("senha-secreta");
    }
}
