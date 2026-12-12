package dev.drizzql.repository;

import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.query.Insert;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import java.util.List;
import java.util.Objects;

public final class RepositoryInsertAll<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Insert query;

    RepositoryInsertAll(
            RepositoryExecutor executor, RepositoryModel<T> model, List<T> entities) {
        if (entities.isEmpty()) {
            throw new IllegalArgumentException("insertAll requires at least one entity");
        }
        Insert insert = Insert.into(model.table());
        List<dev.drizzql.query.InsertRow> rows = entities.stream()
                .map(model::insertRow)
                .toList();
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = insert.values(rows);
    }

    private RepositoryInsertAll(
            RepositoryExecutor executor, RepositoryModel<T> model, Insert query) {
        this.executor = executor;
        this.model = model;
        this.query = query;
    }

    public RepositoryInsertAll<T> onConflictDoNothing(Column<?>... target) {
        return new RepositoryInsertAll<>(executor, model,
                query.onConflictDoNothing(Objects.requireNonNull(target, "target")));
    }

    public RepositoryInsertAll<T> onConflictDoNothing(Key target) {
        return new RepositoryInsertAll<>(executor, model,
                query.onConflictDoNothing(Objects.requireNonNull(target, "target")));
    }

    public RepositoryInsertAll<T> onConflictDoUpdate(ConflictUpdate update) {
        return new RepositoryInsertAll<>(executor, model,
                query.onConflictDoUpdate(Objects.requireNonNull(update, "update")));
    }

    public RepositoryInsertAll<T> onDuplicateKeyUpdate(ConflictUpdate update) {
        return new RepositoryInsertAll<>(executor, model,
                query.onDuplicateKeyUpdate(Objects.requireNonNull(update, "update")));
    }

    public int execute() {
        return executor.insert(query);
    }

    public List<T> returning() {
        return executor.insertReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
    }
}
