package dev.drizzql.query;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class ConflictUpdate {
    final List<Column<?>> target;
    final List<Assignment<?>> assignments;
    final Condition where;

    private ConflictUpdate(
            List<Column<?>> target,
            List<Assignment<?>> assignments,
            Condition where) {
        this.target = List.copyOf(target);
        this.assignments = List.copyOf(assignments);
        this.where = where;
    }

    public static ConflictUpdate target(Column<?>... columns) {
        List<Column<?>> target = List.of(Objects.requireNonNull(columns, "columns"));
        if (target.isEmpty()) {
            throw new IllegalArgumentException("A conflict target must contain at least one column");
        }
        return new ConflictUpdate(target, List.of(), null);
    }

    public static ConflictUpdate target(Key key) {
        return target(Objects.requireNonNull(key, "key").columns().toArray(Column<?>[]::new));
    }

    public static ConflictUpdate any() {
        return new ConflictUpdate(List.of(), List.of(), null);
    }

    public <T> ConflictUpdate set(Column<T> column, T value) {
        return add(Assignment.of(column, value));
    }

    public <T> ConflictUpdate set(Column<T> column, Expression<T> value) {
        return add(Assignment.of(column, value));
    }

    public ConflictUpdate where(Condition condition) {
        return new ConflictUpdate(target, assignments,
                Objects.requireNonNull(condition, "condition"));
    }

    private ConflictUpdate add(Assignment<?> assignment) {
        List<Assignment<?>> next = new ArrayList<>(assignments);
        next.add(assignment);
        return new ConflictUpdate(target, next, where);
    }
}
