package dev.drizzql.jdbc;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Ordering;
import dev.drizzql.query.Projection;
import dev.drizzql.query.Select;
import dev.drizzql.schema.Table;
import java.util.List;
import java.util.Objects;

/** An immutable table-first select builder with explicit terminal list operations. */
public final class TableSelect {
    private final Select query;
    private final SelectExecutor executor;

    TableSelect(Table table, SelectExecutor executor) {
        this(Select.from(Objects.requireNonNull(table, "table")),
                Objects.requireNonNull(executor, "executor"));
    }

    private TableSelect(Select query, SelectExecutor executor) {
        this.query = query;
        this.executor = executor;
    }

    public TableSelect select(Expression<?>... expressions) {
        return new TableSelect(query.select(expressions), executor);
    }

    public TableSelect select(Projection<?>... projections) {
        return new TableSelect(query.select(projections), executor);
    }

    public TableSelect selectAll() {
        return new TableSelect(query.selectAll(), executor);
    }

    public TableSelect selectMissing(Expression<?>... expressions) {
        return new TableSelect(query.selectMissing(expressions), executor);
    }

    public TableSelect selectMissingAs(String aliasPrefix, Expression<?>... expressions) {
        return new TableSelect(query.selectMissingAs(aliasPrefix, expressions), executor);
    }

    public TableSelect innerJoin(Table joined, Condition on) {
        return new TableSelect(query.innerJoin(joined, on), executor);
    }

    public TableSelect leftJoin(Table joined, Condition on) {
        return new TableSelect(query.leftJoin(joined, on), executor);
    }

    public TableSelect rightJoin(Table joined, Condition on) {
        return new TableSelect(query.rightJoin(joined, on), executor);
    }

    public TableSelect fullJoin(Table joined, Condition on) {
        return new TableSelect(query.fullJoin(joined, on), executor);
    }

    public TableSelect where(Condition condition) {
        return new TableSelect(query.where(condition), executor);
    }

    public TableSelect andWhere(Condition condition) {
        return new TableSelect(query.andWhere(condition), executor);
    }

    public TableSelect orderBy(Ordering... orderings) {
        return new TableSelect(query.orderBy(orderings), executor);
    }

    public TableSelect limit(long value) {
        return new TableSelect(query.limit(value), executor);
    }

    public TableSelect offset(long value) {
        return new TableSelect(query.offset(value), executor);
    }

    public <T> List<T> list(RowMapper<T> mapper) {
        Select executable = query.projections().isEmpty() ? query.selectAll() : query;
        return executor.execute(executable, Objects.requireNonNull(mapper, "mapper"));
    }

    public <T> List<T> list(Class<T> rowClass) {
        return list(Records.mapper(rowClass));
    }
}

@FunctionalInterface
interface SelectExecutor {
    <T> List<T> execute(Select query, RowMapper<T> mapper);
}
