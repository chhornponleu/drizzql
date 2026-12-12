package dev.drizzql.repository;

import dev.drizzql.jdbc.DataAccessException;
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Transaction;
import dev.drizzql.schema.Table;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public abstract class DrizzqlRepository<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;

    protected DrizzqlRepository(Drizzql db, Table table) {
        this.executor = RepositoryExecutor.topLevel(Objects.requireNonNull(db, "db"));
        Class<T> entityClass = resolveEntityClass();
        this.model = RepositoryModel.create(
                RepositoryMapping.of(entityClass, Objects.requireNonNull(table, "table")));
    }

    protected DrizzqlRepository(Drizzql db, RepositoryMapping<T> mapping) {
        this.executor = RepositoryExecutor.topLevel(Objects.requireNonNull(db, "db"));
        this.model = RepositoryModel.create(Objects.requireNonNull(mapping, "mapping"));
    }

    RepositoryExecutor executor() {
        return executor;
    }

    RepositoryModel<T> model() {
        return model;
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

    public RepositorySession<T> using(Transaction transaction) {
        return new RepositorySession<>(
                RepositoryExecutor.transaction(
                        Objects.requireNonNull(transaction, "transaction")),
                model);
    }

    @SuppressWarnings("unchecked")
    private Class<T> resolveEntityClass() {
        return (Class<T>) resolveEntityType(getClass());
    }

    private static Class<?> resolveEntityType(Class<?> repositoryClass) {
        Type superclass = repositoryClass.getGenericSuperclass();
        if (superclass instanceof ParameterizedType parameterized
                && parameterized.getRawType() == DrizzqlRepository.class) {
            Type argument = parameterized.getActualTypeArguments()[0];
            if (argument instanceof Class<?> entityClass) {
                return entityClass;
            }
        }
        throw new IllegalArgumentException(
                repositoryClass.getTypeName()
                        + " must directly extend DrizzqlRepository with a concrete entity type "
                        + "or use an explicit RepositoryMapping");
    }

    static <T> T one(List<T> rows, String operation) {
        if (rows.size() != 1) {
            throw new DataAccessException(
                    "Expected one row from " + operation + " but received " + rows.size());
        }
        return rows.getFirst();
    }
}
