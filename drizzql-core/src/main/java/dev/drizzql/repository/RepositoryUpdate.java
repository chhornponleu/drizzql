package dev.drizzql.repository;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import java.util.List;
import java.util.Objects;

public final class RepositoryUpdate<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Update query;
    private final Condition condition;

    RepositoryUpdate(RepositoryExecutor executor, RepositoryModel<T> model) {
        this(executor, model, Update.table(model.table()), null);
    }

    private RepositoryUpdate(
            RepositoryExecutor executor,
            RepositoryModel<T> model,
            Update query,
            Condition condition) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = Objects.requireNonNull(query, "query");
        this.condition = condition;
    }

    public <V> RepositoryUpdate<T> set(Column<V> column, V value) {
        return new RepositoryUpdate<>(executor, model,
                query.set(Objects.requireNonNull(column, "column"), value), condition);
    }

    public <V> RepositoryUpdate<T> set(Column<V> column, Expression<V> value) {
        return new RepositoryUpdate<>(executor, model,
                query.set(Objects.requireNonNull(column, "column"),
                        Objects.requireNonNull(value, "value")), condition);
    }

    public RepositoryUpdate<T> where(Condition where) {
        Condition next = Objects.requireNonNull(where, "where");
        return new RepositoryUpdate<>(executor, model, query.where(next), next);
    }

    public RepositoryUpdate<T> andWhere(Condition additional) {
        Objects.requireNonNull(additional, "additional");
        if (condition == null) {
            return where(additional);
        }
        Condition next = condition.and(additional);
        return new RepositoryUpdate<>(executor, model, query.where(next), next);
    }

    public int execute() {
        requireCondition();
        return executor.update(query);
    }

    public List<T> returning() {
        requireCondition();
        return executor.updateReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
    }

    private void requireCondition() {
        if (condition == null) {
            throw new IllegalStateException("Repository update requires an explicit where(...) condition");
        }
    }
}
