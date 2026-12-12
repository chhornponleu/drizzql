package dev.drizzql.repository;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class RepositorySession<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;

    RepositorySession(RepositoryExecutor executor, RepositoryModel<T> model) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
    }

    public RepositoryInsert<T> insert(T entity) {
        return new RepositoryInsert<>(
                executor, model, Objects.requireNonNull(entity, "entity"));
    }

    public RepositoryInsertAll<T> insertAll(List<T> entities) {
        return new RepositoryInsertAll<>(executor, model, model.requireEntities(entities, "insertAll"));
    }

    @SafeVarargs
    public final RepositoryInsertAll<T> insertAll(T... entities) {
        return insertAll(Arrays.asList(Objects.requireNonNull(entities, "entities")));
    }

    public RepositoryInsertBatch<T> insertBatch(List<T> entities) {
        return new RepositoryInsertBatch<>(
                executor, model.requireEntities(entities, "insertBatch"), model);
    }

    @SafeVarargs
    public final RepositoryInsertBatch<T> insertBatch(T... entities) {
        return insertBatch(Arrays.asList(Objects.requireNonNull(entities, "entities")));
    }

    public RepositoryEntityUpdate<T> update(T entity) {
        return new RepositoryEntityUpdate<>(
                executor, model, model.update(Objects.requireNonNull(entity, "entity")));
    }

    public RepositoryUpdate<T> update() {
        return new RepositoryUpdate<>(executor, model);
    }

    public RepositoryUpdateBatch<T> updateBatch(List<T> entities) {
        return new RepositoryUpdateBatch<>(
                executor, model.requireEntities(entities, "updateBatch")
                        .stream().map(model::update).toList());
    }

    @SafeVarargs
    public final RepositoryUpdateBatch<T> updateBatch(T... entities) {
        return updateBatch(Arrays.asList(Objects.requireNonNull(entities, "entities")));
    }

    public RepositoryEntityDelete<T> delete(T entity) {
        return new RepositoryEntityDelete<>(
                executor, model, model.delete(Objects.requireNonNull(entity, "entity")));
    }

    public RepositoryDelete<T> delete() {
        return new RepositoryDelete<>(executor, model);
    }

    public RepositorySelect<T> select() {
        return new RepositorySelect<>(executor, model);
    }

    public Optional<T> findByKey(Object... keyValues) {
        List<T> rows = select().where(model.keyCondition(keyValues)).limit(1).list();
        return rows.stream().findFirst();
    }

}
