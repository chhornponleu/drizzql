package dev.drizzql.jdbc;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Expression;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** An immutable table-first update that executes when its required condition is supplied. */
public final class TableUpdate {
    private final Update query;
    private final ToIntFunction<Update> executor;

    TableUpdate(Table table, ToIntFunction<Update> executor) {
        this(Update.table(Objects.requireNonNull(table, "table")),
                Objects.requireNonNull(executor, "executor"));
    }

    private TableUpdate(Update query, ToIntFunction<Update> executor) {
        this.query = query;
        this.executor = executor;
    }

    public <T> TableUpdate set(Column<T> column, T value) {
        return new TableUpdate(query.set(column, value), executor);
    }

    public <T> TableUpdate set(Column<T> column, Expression<T> value) {
        return new TableUpdate(query.set(column, value), executor);
    }

    public int where(Condition condition) {
        return executor.applyAsInt(query.where(Objects.requireNonNull(condition, "condition")));
    }
}
