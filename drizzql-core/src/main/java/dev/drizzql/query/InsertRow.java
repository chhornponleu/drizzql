package dev.drizzql.query;

import dev.drizzql.schema.Column;
import java.util.ArrayList;
import java.util.List;

public final class InsertRow {
    final List<Assignment<?>> assignments;

    private InsertRow(List<Assignment<?>> assignments) {
        this.assignments = List.copyOf(assignments);
    }

    public static InsertRow of() {
        return new InsertRow(List.of());
    }

    public <T> InsertRow set(Column<T> column, T value) {
        return add(Assignment.of(column, value));
    }

    public <T> InsertRow set(Column<T> column, Expression<T> value) {
        return add(Assignment.of(column, value));
    }

    private InsertRow add(Assignment<?> assignment) {
        List<Assignment<?>> next = new ArrayList<>(assignments);
        next.add(assignment);
        return new InsertRow(next);
    }
}
