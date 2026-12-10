package dev.drizzql.query;

import dev.drizzql.schema.Column;
import java.util.List;
import java.util.Objects;

public final class RenderedQuery {
    private final String sql;
    private final List<Bind<?>> binds;
    private final List<Column<?>> returnedColumns;
    private final Column<?> generatedKey;

    RenderedQuery(String sql, List<Bind<?>> binds, List<Column<?>> returnedColumns, Column<?> generatedKey) {
        this.sql = Objects.requireNonNull(sql, "sql");
        this.binds = List.copyOf(binds);
        this.returnedColumns = List.copyOf(returnedColumns);
        this.generatedKey = generatedKey;
    }

    public String sql() {
        return sql;
    }

    public List<Bind<?>> binds() {
        return binds;
    }

    public List<Column<?>> returnedColumns() {
        return returnedColumns;
    }

    public Column<?> generatedKey() {
        return generatedKey;
    }

    public boolean requestsGeneratedKey() {
        return generatedKey != null;
    }
}
