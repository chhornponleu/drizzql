package dev.drizzql.jdbc;

import dev.drizzql.query.Bind;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Receives rendered queries before JDBC preparation and optionally after completion.
 * Bind values may contain sensitive data. Callbacks run synchronously.
 */
@FunctionalInterface
public interface QueryLogger {
    void log(String sql, List<Bind<?>> binds);

    default void completed(QueryMetrics metrics) {
    }

    static QueryLogger onCompletion(Consumer<QueryMetrics> consumer) {
        Objects.requireNonNull(consumer, "consumer");
        return new QueryLogger() {
            @Override
            public void log(String sql, List<Bind<?>> binds) {
            }

            @Override
            public void completed(QueryMetrics metrics) {
                consumer.accept(metrics);
            }
        };
    }

    static QueryLogger none() {
        return NoopQueryLogger.INSTANCE;
    }
}

enum NoopQueryLogger implements QueryLogger {
    INSTANCE;

    @Override
    public void log(String sql, List<Bind<?>> binds) {
    }
}
