package com.personalfinance.shared.database;

import org.postgresql.util.PSQLException;

/** Describes a failure for the log. A database message may quote the row, so no message is ever included. */
public final class DatabaseErrors {

    private DatabaseErrors() {
    }

    /** The class of the failure, plus the SQLState and constraint name reported by PostgreSQL, if any. */
    public static String describe(Throwable error) {
        var description = new StringBuilder(error.getClass().getSimpleName());
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof PSQLException psql) {
                var server = psql.getServerErrorMessage();
                // A failure raised by the driver itself, such as a lost connection, has no server message.
                append(description, "sqlState", server == null ? psql.getSQLState() : server.getSQLState());
                append(description, "constraint", server == null ? null : server.getConstraint());
                break;
            }
        }
        return description.toString();
    }

    private static void append(StringBuilder description, String name, String value) {
        if (value != null) {
            description.append(' ').append(name).append('=').append(value);
        }
    }
}
