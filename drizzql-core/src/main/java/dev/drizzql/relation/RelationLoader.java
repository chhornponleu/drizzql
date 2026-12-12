package dev.drizzql.relation;

import dev.drizzql.jdbc.Row;
import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Condition;
import dev.drizzql.query.Join;
import dev.drizzql.query.Select;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

public final class RelationLoader {
    private final QueryExecutor executor;

    public RelationLoader(QueryExecutor executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public <R> RelationQuery<R> query(Select rootQuery, Class<R> rootClass) {
        return new RelationQuery<>(this, rootQuery, rootClass);
    }

    public <R> RelationQuery<R> query(Select rootQuery, RowMapper<R> rootMapper) {
        return new RelationQuery<>(this, rootQuery, rootMapper);
    }

    public <R> List<R> loadRoots(Select rootQuery, RowMapper<R> rootMapper) {
        return executor.select(rootQuery, rootMapper);
    }

    public <R> List<R> loadRoots(Select rootQuery, Class<R> rowClass) {
        return loadRoots(rootQuery, Records.mapper(rowClass));
    }

    public <R, C> RelatedRows<R, C> load(
            Relationship relationship,
            List<R> roots,
            Function<R, RowKey> rootKey,
            Select childQuery,
            RowMapper<C> childMapper) {
        return load(relationship, roots, rootKey, childQuery, childMapper, RelationOptions.defaults());
    }

    public <R, C> RelatedRows<R, C> load(
            Relationship relationship,
            List<R> roots,
            Function<R, RowKey> rootKey,
            Select childQuery,
            Class<C> rowClass) {
        return load(relationship, roots, rootKey, childQuery, rowClass, RelationOptions.defaults());
    }

    public <R, C> RelatedRows<R, C> load(
            Relationship relationship,
            List<R> roots,
            Function<R, RowKey> rootKey,
            Select childQuery,
            RowMapper<C> childMapper,
            RelationOptions options) {
        Objects.requireNonNull(relationship, "relationship");
        Objects.requireNonNull(roots, "roots");
        Objects.requireNonNull(rootKey, "rootKey");
        Objects.requireNonNull(childQuery, "childQuery");
        Objects.requireNonNull(childMapper, "childMapper");
        Objects.requireNonNull(options, "options");
        if (childQuery.hasPagination()) {
            throw new IllegalArgumentException("Per-relationship pagination is not supported; page roots instead");
        }
        validateQueryShape(relationship, childQuery);

        LinkedHashSet<RowKey> distinctKeys = new LinkedHashSet<>();
        for (R root : roots) {
            RowKey key = rootKey.apply(root);
            if (key == null) {
                continue;
            }
            if (key.arity() != relationship.sourceKey().columns().size()) {
                throw new IllegalArgumentException("Root key arity " + key.arity()
                        + " does not match relationship arity " + relationship.sourceKey().columns().size());
            }
            if (!key.containsNull()) {
                distinctKeys.add(key);
            }
        }
        Map<RowKey, List<C>> childrenByKey = new LinkedHashMap<>();
        if (distinctKeys.isEmpty()) {
            return new RelatedRows<>(roots, rootKey, childrenByKey, relationship.cardinality());
        }

        int fixedBinds = fixedBindCount(childQuery, relationship);
        int configuredBudget = options.bindBudget() == null
                ? executor.dialect().capabilities().bindLimit()
                : options.bindBudget();
        int bindBudget = Math.min(configuredBudget, executor.dialect().capabilities().bindLimit());
        int lookupArity = relationship.targetKey().columns().size();
        int keysPerBatch = (bindBudget - fixedBinds) / lookupArity;
        if (keysPerBatch < 1) {
            throw new IllegalArgumentException("Bind budget " + bindBudget
                    + " cannot hold the fixed " + fixedBinds
                    + " parameters plus one " + lookupArity + "-column lookup key");
        }

        List<RowKey> allKeys = List.copyOf(distinctKeys);
        Select queryWithRequiredColumns = addRequiredColumns(relationship, childQuery);
        for (int from = 0; from < allKeys.size(); from += keysPerBatch) {
            List<RowKey> batch = allKeys.subList(from, Math.min(allKeys.size(), from + keysPerBatch));
            Condition lookup = batchCondition(lookupKey(relationship), batch);
            Select batchQuery = queryWithRequiredColumns.andWhere(lookup);
            Key groupingKey = groupingKey(relationship);
            List<Loaded<C>> loadedRows = executor.select(batchQuery, (row, rowNumber) ->
                    new Loaded<>(keyFrom(row, groupingKey), childMapper.map(row, rowNumber)));
            for (Loaded<C> loaded : loadedRows) {
                childrenByKey.computeIfAbsent(loaded.key(), ignored -> new ArrayList<>()).add(loaded.value());
            }
        }
        if (relationship.cardinality() == Relationship.Cardinality.MANY_TO_ONE) {
            childrenByKey.values().forEach(values -> {
                if (values.size() > 1) {
                    throw new IllegalStateException(
                            "A many-to-one relationship returned multiple target rows for one key");
                }
            });
        }
        return new RelatedRows<>(roots, rootKey, childrenByKey, relationship.cardinality());
    }

    public <R, C> RelatedRows<R, C> load(
            Relationship relationship,
            List<R> roots,
            Function<R, RowKey> rootKey,
            Select childQuery,
            Class<C> rowClass,
            RelationOptions options) {
        return load(relationship, roots, rootKey, childQuery, Records.mapper(rowClass), options);
    }

    private static void validateQueryShape(Relationship relationship, Select query) {
        Key target = relationship.targetKey();
        if (target.table() != query.table()) {
            throw new IllegalArgumentException("The target key must belong to the child query's table reference");
        }
    }

    private static Select addRequiredColumns(Relationship relationship, Select query) {
        Select result = query.selectMissingAs(
                "__drizzql_target_",
                relationship.targetKey().columns().toArray(Column[]::new));
        if (relationship.cardinality() == Relationship.Cardinality.MANY_TO_MANY) {
            Condition join = joinCondition(
                    relationship.junctionTargetKey(),
                    relationship.targetKey());
            result = result.innerJoin(relationship.junctionSourceKey().table(), join)
                    .selectMissingAs(
                            "__drizzql_owner_",
                            relationship.junctionSourceKey().columns().toArray(Column[]::new));
        }
        return result;
    }

    private static Condition joinCondition(Key left, Key right) {
        Condition result = null;
        for (int index = 0; index < left.columns().size(); index++) {
            @SuppressWarnings("unchecked")
            Column<Object> source = (Column<Object>) left.columns().get(index);
            @SuppressWarnings("unchecked")
            dev.drizzql.query.Expression<Object> target =
                    (dev.drizzql.query.Expression<Object>) right.columns().get(index);
            Condition equality = source.eq(target);
            result = result == null ? equality : result.and(equality);
        }
        return result;
    }

    private static Key lookupKey(Relationship relationship) {
        return relationship.cardinality() == Relationship.Cardinality.MANY_TO_MANY
                ? relationship.junctionSourceKey()
                : relationship.targetKey();
    }

    private static Key groupingKey(Relationship relationship) {
        return relationship.cardinality() == Relationship.Cardinality.MANY_TO_MANY
                ? relationship.junctionSourceKey()
                : relationship.targetKey();
    }

    private static int fixedBindCount(Select query, Relationship relationship) {
        int count = query.where() == null ? 0 : query.where().bindCount();
        for (Join join : query.joins()) {
            count += join.on().bindCount();
        }
        return count;
    }

    private static Condition batchCondition(Key key, List<RowKey> rowKeys) {
        if (key.columns().size() == 1) {
            return singleColumnBatchCondition(key.columns().getFirst(), rowKeys);
        }
        Condition batch = null;
        for (RowKey rowKey : rowKeys) {
            Condition single = null;
            for (int index = 0; index < key.columns().size(); index++) {
                Condition equality = Condition.columnEquals(
                        key.columns().get(index),
                        rowKey.values().get(index));
                single = single == null ? equality : single.and(equality);
            }
            batch = batch == null ? single : batch.or(single);
        }
        return batch;
    }

    private static <T> Condition singleColumnBatchCondition(Column<T> column, List<RowKey> rowKeys) {
        List<T> values = new ArrayList<>(rowKeys.size());
        for (RowKey rowKey : rowKeys) {
            Object value = rowKey.values().getFirst();
            if (!column.javaType().isInstance(value)) {
                throw new IllegalArgumentException("Key value " + value + " is not assignable to "
                        + column.javaType().getTypeName());
            }
            values.add(column.javaType().cast(value));
        }
        return column.in(values);
    }

    private static RowKey keyFrom(Row row, Key key) {
        List<Object> values = new ArrayList<>(key.columns().size());
        for (Column<?> column : key.columns()) {
            values.add(row.get(column));
        }
        return new RowKey(values);
    }

    private record Loaded<C>(RowKey key, C value) {
    }
}
