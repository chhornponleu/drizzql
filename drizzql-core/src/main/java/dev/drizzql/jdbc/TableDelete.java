package dev.drizzql.jdbc;

import dev.drizzql.query.Condition;
import dev.drizzql.query.Delete;
import dev.drizzql.schema.Table;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** A table-first delete that executes only after its required condition is supplied. */
public final class TableDelete {
    private final Delete query;
    private final ToIntFunction<Delete> executor;

    TableDelete(Table table, ToIntFunction<Delete> executor) {
        this.query = Delete.from(Objects.requireNonNull(table, "table"));
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    public int where(Condition condition) {
        return executor.applyAsInt(query.where(Objects.requireNonNull(condition, "condition")));
    }
}
