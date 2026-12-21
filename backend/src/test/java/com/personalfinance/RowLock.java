package com.personalfinance;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * A connection in an open transaction that holds {@code FOR UPDATE} on one row. The test starts the work that needs
 * the row and calls {@link #awaitWaiters}, so no sleep is used as synchronization.
 */
public final class RowLock implements AutoCloseable {

    private final Connection connection;
    private final String id;
    private boolean finished;

    /** {@code table} goes into the SQL as it is, so pass only a constant. */
    public RowLock(DataSource dataSource, String table, String id) throws SQLException {
        this.id = id;
        this.connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        try (var select = connection.prepareStatement("SELECT 1 FROM " + table + " WHERE id = ?::uuid FOR UPDATE")) {
            select.setString(1, id);
            select.execute();
        }
    }

    /** Waits until PostgreSQL reports exactly that many statements on the table waiting for a lock. */
    public static void awaitWaiters(JdbcTemplate jdbcTemplate, String table, int expected) throws InterruptedException {
        var deadline = System.nanoTime() + 15_000_000_000L;
        while (System.nanoTime() < deadline) {
            var waiting = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                    + " AND datname = current_database() AND query ILIKE '%' || ? || '%'", Integer.class, table);
            if (waiting != null && waiting == expected) {
                return;
            }
            Thread.sleep(25); // polling the database, not synchronizing
        }
        throw new AssertionError("Not " + expected + " statement(s) on " + table
                + " waiting for the row lock: the code under test does not lock the row");
    }

    /** Runs one statement in the transaction, with the id of the locked row as its only parameter. */
    public void execute(String sql) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            statement.executeUpdate();
        }
    }

    public void commit() throws SQLException {
        connection.commit();
        finished = true;
    }

    @Override
    public void close() throws SQLException {
        if (!finished) {
            connection.rollback();
        }
        connection.close();
    }
}
