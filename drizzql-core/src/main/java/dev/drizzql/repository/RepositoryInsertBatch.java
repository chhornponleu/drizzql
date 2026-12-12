package dev.drizzql.repository;

import dev.drizzql.query.Insert;
import java.util.List;
import java.util.Objects;

public final class RepositoryInsertBatch<T> {
    private final RepositoryExecutor executor;
    private final List<Insert> queries;

    RepositoryInsertBatch(
            RepositoryExecutor executor, List<T> entities, RepositoryModel<T> model) {
        this(executor, entities.stream().map(model::insert).toList());
    }

    RepositoryInsertBatch(RepositoryExecutor executor, List<Insert> queries) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.queries = List.copyOf(Objects.requireNonNull(queries, "queries"));
        if (queries.isEmpty()) {
            throw new IllegalArgumentException("insertBatch requires at least one entity");
        }
    }

    public int[] execute() {
        return executor.insertBatch(queries);
    }
}
