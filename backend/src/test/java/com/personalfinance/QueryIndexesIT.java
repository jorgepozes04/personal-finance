package com.personalfinance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class QueryIndexesIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void indexesForUserQueriesExist() {
        var indexes = jdbcTemplate.queryForList("SELECT indexname FROM pg_indexes WHERE schemaname = 'public'",
                String.class);

        assertThat(indexes).contains("invoices_user_due_on_idx", "invoices_user_due_month_idx",
                "transactions_user_pending_due_on_idx");
    }
}
