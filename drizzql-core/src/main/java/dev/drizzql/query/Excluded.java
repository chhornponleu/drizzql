package dev.drizzql.query;

import dev.drizzql.schema.Column;
import java.util.Objects;

public final class Excluded<T> extends Expression<T> {
    private final Column<T> column;

    private Excluded(Column<T> column) {
        super(column.javaType());
        this.column = column;
    }

    public static <T> Excluded<T> of(Column<T> column) {
        return new Excluded<>(Objects.requireNonNull(column, "column"));
    }

    public Column<T> column() {
        return column;
    }
}
