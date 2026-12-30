package com.personalfinance.shared.database;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;

class DatabaseErrorsTest {

    @Test
    void describesStateAndConstraintWithoutTheMessage() {
        var psql = new PSQLException(new ServerErrorMessage(
                "SERROR\0C23514\0Mnew row violates check constraint\0nmy_check\0Dsecret row (Aluguel, 1800.00)\0"));

        var description = DatabaseErrors.describe(new DataIntegrityViolationException("x", psql));

        assertThat(description).isEqualTo("DataIntegrityViolationException sqlState=23514 constraint=my_check")
                .doesNotContain("Aluguel", "1800");
    }

    @Test
    void describesOnlyTheClassWithoutADatabaseCause() {
        assertThat(DatabaseErrors.describe(new IllegalStateException("secret"))).isEqualTo("IllegalStateException");
    }
}
