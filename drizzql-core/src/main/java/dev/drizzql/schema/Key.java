package dev.drizzql.schema;

import java.util.List;
import java.util.Objects;

public record Key(List<Column<?>> columns) {
    public Key {
        Objects.requireNonNull(columns, "columns");
        if (columns.isEmpty()) {
            throw new IllegalArgumentException("A key must contain at least one column");
        }
        Table owner = columns.getFirst().table();
        if (columns.stream().anyMatch(column -> column.table() != owner)) {
            throw new IllegalArgumentException("Every column in a key must belong to the same table reference");
        }
        columns = List.copyOf(columns);
    }

    public static Key of(Column<?>... columns) {
        return new Key(List.of(columns));
    }

    public Table table() {
        return columns.getFirst().table();
    }
}
