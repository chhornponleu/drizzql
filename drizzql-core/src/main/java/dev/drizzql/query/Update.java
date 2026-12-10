package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Update {
    final Table table;
    final List<Assignment<?>> assignments;
    final Condition where;
    final List<Column<?>> returnedColumns;

    private Update(
            Table table,
            List<Assignment<?>> assignments,
            Condition where,
            List<Column<?>> returnedColumns) {
        this.table = Objects.requireNonNull(table, "table");
        this.assignments = List.copyOf(assignments);
        this.where = where;
        this.returnedColumns = List.copyOf(returnedColumns);
    }

    public static Update table(Table table) {
        return new Update(table, List.of(), null, List.of());
    }

    public <T> Update set(Column<T> column, T value) {
        return add(Assignment.of(column, value));
    }

    public <T> Update set(Column<T> column, Expression<T> value) {
        return add(Assignment.of(column, value));
    }

    private Update add(Assignment<?> assignment) {
        List<Assignment<?>> next = new ArrayList<>(assignments);
        next.add(assignment);
        return new Update(table, next, where, returnedColumns);
    }

    public Update where(Condition condition) {
        return new Update(table, assignments, Objects.requireNonNull(condition, "condition"), returnedColumns);
    }

    public Update returning(Column<?>... columns) {
        List<Column<?>> next = new ArrayList<>(returnedColumns);
        next.addAll(List.of(Objects.requireNonNull(columns, "columns")));
        return new Update(table, assignments, where, next);
    }

    public RenderedQuery render(Dialect dialect) {
        return SqlRenderer.render(this, dialect);
    }
}
