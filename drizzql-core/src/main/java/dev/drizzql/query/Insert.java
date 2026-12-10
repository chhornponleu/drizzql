package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Insert {
    final Table table;
    final List<Assignment<?>> assignments;
    final List<Column<?>> returnedColumns;
    final Column<?> generatedKey;

    private Insert(
            Table table,
            List<Assignment<?>> assignments,
            List<Column<?>> returnedColumns,
            Column<?> generatedKey) {
        this.table = Objects.requireNonNull(table, "table");
        this.assignments = List.copyOf(assignments);
        this.returnedColumns = List.copyOf(returnedColumns);
        this.generatedKey = generatedKey;
    }

    public static Insert into(Table table) {
        return new Insert(table, List.of(), List.of(), null);
    }

    public <T> Insert set(Column<T> column, T value) {
        return add(Assignment.of(column, value));
    }

    public <T> Insert set(Column<T> column, Expression<T> value) {
        return add(Assignment.of(column, value));
    }

    private Insert add(Assignment<?> assignment) {
        List<Assignment<?>> next = new ArrayList<>(assignments);
        next.add(assignment);
        return new Insert(table, next, returnedColumns, generatedKey);
    }

    public Insert returning(Column<?>... columns) {
        List<Column<?>> next = new ArrayList<>(returnedColumns);
        next.addAll(List.of(Objects.requireNonNull(columns, "columns")));
        return new Insert(table, assignments, next, generatedKey);
    }

    public Insert generatedKey(Column<?> column) {
        if (generatedKey != null) {
            throw new IllegalStateException("Only one generated-key operation is supported per insert");
        }
        return new Insert(table, assignments, returnedColumns, Objects.requireNonNull(column, "column"));
    }

    public RenderedQuery render(Dialect dialect) {
        return SqlRenderer.render(this, dialect);
    }
}
