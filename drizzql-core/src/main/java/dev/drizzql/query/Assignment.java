package dev.drizzql.query;

import dev.drizzql.schema.Column;
import java.util.Objects;

public final class Assignment<T> {
    private final Column<T> column;
    private final Expression<T> value;

    private Assignment(Column<T> column, Expression<T> value) {
        this.column = Objects.requireNonNull(column, "column");
        this.value = Objects.requireNonNull(value, "value");
    }

    public static <T> Assignment<T> of(Column<T> column, T value) {
        Objects.requireNonNull(column, "column");
        return new Assignment<>(column, Literal.of(value, column.javaType()));
    }

    public static <T> Assignment<T> of(Column<T> column, Expression<T> value) {
        return new Assignment<>(column, value);
    }

    public Column<T> column() {
        return column;
    }

    public Expression<T> value() {
        return value;
    }
}
