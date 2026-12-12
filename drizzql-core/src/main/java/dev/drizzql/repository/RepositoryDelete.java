package dev.drizzql.repository;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Delete;
import dev.drizzql.schema.Column;
import java.util.List;
import java.util.Objects;

public final class RepositoryDelete<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Delete query;
    private final boolean conditioned;

    RepositoryDelete(RepositoryExecutor executor, RepositoryModel<T> model) {
        this(executor, model, Delete.from(model.table()), false);
    }

    private RepositoryDelete(
            RepositoryExecutor executor,
            RepositoryModel<T> model,
            Delete query,
            boolean conditioned) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = Objects.requireNonNull(query, "query");
        this.conditioned = conditioned;
    }

    public RepositoryDelete<T> where(Condition condition) {
        return new RepositoryDelete<>(executor, model,
                query.where(Objects.requireNonNull(condition, "condition")), true);
    }

    public int execute() {
        requireCondition();
        return executor.delete(query);
    }

    public List<T> returning() {
        requireCondition();
        return executor.deleteReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
    }

    private void requireCondition() {
        if (!conditioned) {
            throw new IllegalStateException("Repository delete requires an explicit where(...) condition");
        }
    }
}
