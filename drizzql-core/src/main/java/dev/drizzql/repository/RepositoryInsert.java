package dev.drizzql.repository;

import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.query.Insert;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class RepositoryInsert<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final T entity;
    private final Insert query;
    private final Set<Column<?>> includedGeneratedColumns;

    RepositoryInsert(RepositoryExecutor executor, RepositoryModel<T> model, T entity) {
        this(executor, model, entity, model.insert(entity),
                Set.of());
    }

    private RepositoryInsert(
            RepositoryExecutor executor,
            RepositoryModel<T> model,
            T entity,
            Insert query,
            Set<Column<?>> includedGeneratedColumns) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.entity = Objects.requireNonNull(entity, "entity");
        this.query = Objects.requireNonNull(query, "query");
        this.includedGeneratedColumns = Collections.unmodifiableSet(
                newIdentitySet(includedGeneratedColumns));
    }

    public RepositoryInsert<T> onConflictDoNothing(Column<?>... target) {
        return new RepositoryInsert<>(executor, model,
                entity,
                query.onConflictDoNothing(Objects.requireNonNull(target, "target")),
                includedGeneratedColumns);
    }

    public RepositoryInsert<T> onConflictDoNothing(Key target) {
        return new RepositoryInsert<>(executor, model,
                entity,
                query.onConflictDoNothing(Objects.requireNonNull(target, "target")),
                includedGeneratedColumns);
    }

    public RepositoryInsert<T> onConflictDoUpdate(ConflictUpdate update) {
        return new RepositoryInsert<>(executor, model,
                entity,
                query.onConflictDoUpdate(Objects.requireNonNull(update, "update")),
                includedGeneratedColumns);
    }

    public RepositoryInsert<T> onDuplicateKeyUpdate(ConflictUpdate update) {
        return new RepositoryInsert<>(executor, model,
                entity,
                query.onDuplicateKeyUpdate(Objects.requireNonNull(update, "update")),
                includedGeneratedColumns);
    }

    public RepositoryInsert<T> includeGenerated(Column<?>... columns) {
        Objects.requireNonNull(columns, "columns");
        Insert next = query;
        Set<Column<?>> included = newIdentitySet(includedGeneratedColumns);
        for (Column<?> column : columns) {
            Column<?> checked = Objects.requireNonNull(column, "column");
            if (!included.add(checked)) {
                throw new IllegalArgumentException("Generated column " + checked.name()
                        + " is already included");
            }
            next = model.includeGenerated(next, entity, checked);
        }
        return new RepositoryInsert<>(executor, model, entity, next, included);
    }

    public int execute() {
        return executor.insert(query);
    }

    public T returning() {
        List<T> rows = executor.insertReturning(
                query.returning(model.columns().toArray(Column<?>[]::new)),
                model.mapper());
        return DrizzqlRepository.one(rows, "insert");
    }

    @SuppressWarnings("unchecked")
    public <K> K generatedKey() {
        Column<K> column = (Column<K>) model.generatedKeyColumn();
        return executor.insertGeneratedKey(query.generatedKey(column), column);
    }

    public <K> K generatedKey(Column<K> column) {
        Objects.requireNonNull(column, "column");
        if (column.table() != model.table()) {
            throw new IllegalArgumentException("Generated key column must belong to "
                    + model.table().name());
        }
        if (!model.isGenerated(column)) {
            throw new IllegalArgumentException(
                    "Column " + column.name() + " is not configured as generated");
        }
        return executor.insertGeneratedKey(query.generatedKey(column), column);
    }

    private static Set<Column<?>> newIdentitySet(Set<Column<?>> source) {
        Set<Column<?>> result = Collections.newSetFromMap(new IdentityHashMap<>());
        result.addAll(source);
        return result;
    }
}
