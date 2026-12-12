package dev.drizzql.repository;

import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import java.util.List;
import java.util.Objects;

public final class RepositoryEntityUpdate<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Update query;

    RepositoryEntityUpdate(
            RepositoryExecutor executor, RepositoryModel<T> model, Update query) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = Objects.requireNonNull(query, "query");
    }

    public int execute() {
        return executor.update(query);
    }

    public T returning() {
        List<T> rows = executor.updateReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
        return DrizzqlRepository.one(rows, "update");
    }
}
