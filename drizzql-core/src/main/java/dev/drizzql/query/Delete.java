package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialect;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Delete {
    final Table table;
    final Condition where;
    final List<Column<?>> returnedColumns;

    private Delete(Table table, Condition where, List<Column<?>> returnedColumns) {
        this.table = Objects.requireNonNull(table, "table");
        this.where = where;
        this.returnedColumns = List.copyOf(returnedColumns);
    }

    public static Delete from(Table table) {
        return new Delete(table, null, List.of());
    }

    public Delete where(Condition condition) {
        return new Delete(table, Objects.requireNonNull(condition, "condition"), returnedColumns);
    }

    public Delete returning(Column<?>... columns) {
        List<Column<?>> next = new ArrayList<>(returnedColumns);
        next.addAll(List.of(Objects.requireNonNull(columns, "columns")));
        return new Delete(table, where, next);
    }

    public RenderedQuery render(Dialect dialect) {
        return SqlRenderer.render(this, dialect);
    }
}
