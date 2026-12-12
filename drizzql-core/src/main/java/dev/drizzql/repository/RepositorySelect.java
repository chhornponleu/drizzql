package dev.drizzql.repository;

import dev.drizzql.jdbc.Records;
import dev.drizzql.jdbc.RowMapper;
import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Ordering;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.schema.Table;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class RepositorySelect<T> {
    private final RepositoryExecutor executor;
    private final RepositoryModel<T> model;
    private final Select query;

    RepositorySelect(RepositoryExecutor executor, RepositoryModel<T> model) {
        this(executor, model, Select.from(model.table()));
    }

    private RepositorySelect(
            RepositoryExecutor executor, RepositoryModel<T> model, Select query) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.model = Objects.requireNonNull(model, "model");
        this.query = Objects.requireNonNull(query, "query");
    }

    public RepositorySelect<T> select(Expression<?>... expressions) {
        return new RepositorySelect<>(executor, model,
                query.select(Objects.requireNonNull(expressions, "expressions")));
    }

    public RepositorySelect<T> select(Projection<?>... projections) {
        return new RepositorySelect<>(executor, model,
                query.select(Objects.requireNonNull(projections, "projections")));
    }

    public RepositorySelect<T> innerJoin(Table table, Condition on) {
        return new RepositorySelect<>(executor, model, query.innerJoin(table, on));
    }

    public RepositorySelect<T> leftJoin(Table table, Condition on) {
        return new RepositorySelect<>(executor, model, query.leftJoin(table, on));
    }

    public RepositorySelect<T> rightJoin(Table table, Condition on) {
        return new RepositorySelect<>(executor, model, query.rightJoin(table, on));
    }

    public RepositorySelect<T> fullJoin(Table table, Condition on) {
        return new RepositorySelect<>(executor, model, query.fullJoin(table, on));
    }

    public RepositorySelect<T> where(Condition condition) {
        return new RepositorySelect<>(executor, model,
                query.where(Objects.requireNonNull(condition, "condition")));
    }

    public RepositorySelect<T> andWhere(Condition condition) {
        return new RepositorySelect<>(executor, model,
                query.andWhere(Objects.requireNonNull(condition, "condition")));
    }

    public RepositorySelect<T> orderBy(Ordering... orderings) {
        return new RepositorySelect<>(executor, model,
                query.orderBy(Objects.requireNonNull(orderings, "orderings")));
    }

    public RepositorySelect<T> limit(long limit) {
        return new RepositorySelect<>(executor, model, query.limit(limit));
    }

    public RepositorySelect<T> offset(long offset) {
        return new RepositorySelect<>(executor, model, query.offset(offset));
    }

    public List<T> list() {
        return list(model.mapper());
    }

    public <R> List<R> list(Class<R> rowClass) {
        return list(Records.mapper(Objects.requireNonNull(rowClass, "rowClass")));
    }

    public <R> List<R> list(RowMapper<R> mapper) {
        return executor.select(model.select(query), Objects.requireNonNull(mapper, "mapper"));
    }

    public Optional<T> first() {
        return new RepositorySelect<>(executor, model, query.limit(1))
                .list()
                .stream()
                .findFirst();
    }

    public <C> RepositoryRelationQuery<T> with(
            RepositoryRelation<T, C> relation) {
        return new RepositoryRelationQuery<>(
                executor,
                model,
                query,
                Objects.requireNonNull(relation, "relation"));
    }
}
