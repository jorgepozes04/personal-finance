package com.personalfinance.dashboard.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.personalfinance.category.model.CategoryType;
import com.personalfinance.dashboard.dto.AgendaItemResponse;
import com.personalfinance.dashboard.dto.AgendaKind;
import com.personalfinance.dashboard.dto.TotalsResponse;

/**
 * Every figure of the dashboard is summed by the database (ADR 0008). It reads the tables of transactions and cards
 * directly, so a change to them must change the queries here; the integration tests catch it. Every query filters by
 * user (ADR 0004).
 */
@Repository
public class DashboardRepository {

    /** Transactions, except skipped ones, and installments, which are expenses of their invoice's due date. */
    private static final String ENTRIES = """
            SELECT t.type AS type, t.amount AS amount, t.due_on AS due_on, t.status = 'SETTLED' AS done
              FROM transactions t
             WHERE t.user_id = :userId AND t.status <> 'SKIPPED'
            UNION ALL
            SELECT 'EXPENSE', n.amount, i.due_on, i.paid_on IS NOT NULL
              FROM installments n
              JOIN invoices i ON i.id = n.invoice_id AND i.user_id = n.user_id
             WHERE n.user_id = :userId
            """;

    /** Pending transactions and unpaid invoices, with the invoice's total as its amount. */
    private static final String PENDING = """
            SELECT 'TRANSACTION' AS kind, t.id AS id, t.description AS description, t.due_on AS due_on,
                   t.amount AS amount, t.type AS type
              FROM transactions t
             WHERE t.user_id = :userId AND t.status = 'PENDING' AND t.due_on %1$s
            UNION ALL
            SELECT 'INVOICE', i.id, c.name, i.due_on,
                   (SELECT coalesce(sum(n.amount), 0) FROM installments n
                     WHERE n.invoice_id = i.id AND n.user_id = i.user_id),
                   'EXPENSE'
              FROM invoices i
              JOIN credit_cards c ON c.id = i.card_id AND c.user_id = i.user_id
             WHERE i.user_id = :userId AND i.paid_on IS NULL AND i.due_on %1$s
            ORDER BY due_on, description, id
            """;

    private final JdbcClient jdbc;

    public DashboardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Income and expense of the entries due in {@code [from, to)}; a type without entries is zero. */
    public Map<CategoryType, TotalsResponse> totals(UUID userId, LocalDate from, LocalDate to) {
        var totals = new EnumMap<CategoryType, TotalsResponse>(CategoryType.class);
        jdbc.sql("""
                SELECT type, coalesce(sum(amount), 0) AS expected,
                       coalesce(sum(amount) FILTER (WHERE done), 0) AS realized
                  FROM (""" + ENTRIES + """
                       ) e
                 WHERE due_on >= :from AND due_on < :to
                 GROUP BY type
                """)
                .param("userId", userId).param("from", from).param("to", to)
                .query(rs -> {
                    totals.put(CategoryType.valueOf(rs.getString("type")),
                            new TotalsResponse(money(rs.getBigDecimal("expected")), money(rs.getBigDecimal("realized"))));
                });
        return totals;
    }

    /** Pending items due before {@code before}, by due date, description and id. */
    public List<AgendaItemResponse> pendingBefore(UUID userId, LocalDate before) {
        return pending(userId, "< :to", null, before);
    }

    /** Pending items due from {@code from} to {@code to}, both included. */
    public List<AgendaItemResponse> pendingBetween(UUID userId, LocalDate from, LocalDate to) {
        return pending(userId, "BETWEEN :from AND :to", from, to);
    }

    /** The unpaid invoices due on or after {@code from}. */
    public BigDecimal committedFrom(UUID userId, LocalDate from) {
        var committed = jdbc.sql("""
                SELECT coalesce(sum(n.amount), 0)
                  FROM installments n
                  JOIN invoices i ON i.id = n.invoice_id AND i.user_id = n.user_id
                 WHERE n.user_id = :userId AND i.paid_on IS NULL AND i.due_on >= :from
                """).param("userId", userId).param("from", from).query(BigDecimal.class).single();
        return money(committed);
    }

    private List<AgendaItemResponse> pending(UUID userId, String condition, LocalDate from, LocalDate to) {
        var statement = jdbc.sql(PENDING.formatted(condition)).param("userId", userId).param("to", to);
        if (from != null) {
            statement = statement.param("from", from);
        }
        return statement.query((rs, row) -> new AgendaItemResponse(AgendaKind.valueOf(rs.getString("kind")),
                rs.getObject("id", UUID.class), rs.getString("description"), rs.getObject("due_on", LocalDate.class),
                money(rs.getBigDecimal("amount")), CategoryType.valueOf(rs.getString("type")))).list();
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2);
    }
}
