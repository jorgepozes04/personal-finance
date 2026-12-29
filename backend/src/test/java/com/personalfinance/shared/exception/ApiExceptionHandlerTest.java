package com.personalfinance.shared.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

class ApiExceptionHandlerTest {

    private final ExceptionHandlerMethodResolver resolver =
            new ExceptionHandlerMethodResolver(ApiExceptionHandler.class);

    @Test
    void answersUnhandledDatabaseErrorsWithAGenericMessage() {
        var problem = new ApiExceptionHandler().handleDatabaseError(new DataIntegrityViolationException("secret"));

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail()).isEqualTo("Ocorreu um erro inesperado. Tente de novo.");
    }

    @Test
    void keepsConcurrencyFailuresOutOfTheDatabaseErrorHandler() {
        assertThat(resolver.resolveMethodByThrowable(new CannotAcquireLockException("x")).getName())
                .isEqualTo("handleConcurrentChange");
        assertThat(resolver.resolveMethodByThrowable(new ObjectOptimisticLockingFailureException("x", null)).getName())
                .isEqualTo("handleConcurrentChange");
        assertThat(resolver.resolveMethodByThrowable(new DataIntegrityViolationException("x")).getName())
                .isEqualTo("handleDatabaseError");
    }
}
