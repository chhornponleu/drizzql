package dev.drizzql.repository;

import dev.drizzql.query.Update;
import java.util.List;
import java.util.Objects;

public final class RepositoryUpdateBatch<T> {
    private final RepositoryExecutor executor;
    private final List<Update> queries;

    RepositoryUpdateBatch(RepositoryExecutor executor, List<Update> queries) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.queries = List.copyOf(Objects.requireNonNull(queries, "queries"));
        if (queries.isEmpty()) {
            throw new IllegalArgumentException("updateBatch requires at least one entity");
        }
    }

    public int[] execute() {
        return executor.updateBatch(queries);
    }
}
