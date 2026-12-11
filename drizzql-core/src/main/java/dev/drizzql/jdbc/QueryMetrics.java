package dev.drizzql.jdbc;

import dev.drizzql.query.Bind;
import java.util.List;
import java.util.Objects;

/**
 * Timing and outcome of one JDBC operation, including result mapping and resource closure.
 */
public record QueryMetrics(String sql, List<Bind<?>> binds, long elapsedNanos, boolean success) {
    public QueryMetrics {
        Objects.requireNonNull(sql, "sql");
        binds = List.copyOf(binds);
        if (elapsedNanos < 0) {
            throw new IllegalArgumentException("elapsedNanos must not be negative");
        }
    }
}
