package dev.drizzql.repository;

import dev.drizzql.query.Delete;
import dev.drizzql.schema.Column;
import java.util.List;
import java.util.Objects;

public final class RepositoryEntityDelete<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Delete query;

    RepositoryEntityDelete(
            RepositoryExecutor executor, RepositoryModel<T> model, Delete query) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = Objects.requireNonNull(query, "query");
    }

    public int execute() {
        return executor.delete(query);
    }

    public T returning() {
        List<T> rows = executor.deleteReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
        return DrizzqlRepository.one(rows, "delete");
    }
}
