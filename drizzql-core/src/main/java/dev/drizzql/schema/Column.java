package dev.drizzql.schema;

import dev.drizzql.query.Expression;
import dev.drizzql.query.Excluded;
import java.util.Objects;

public class Column<T> extends Expression<T> {
    private final Table table;
    private final String name;
    private final SqlType sqlType;
    private final boolean nullable;

    Column(Table table, String name, Class<T> javaType, SqlType sqlType, boolean nullable) {
        super(javaType);
        this.table = Objects.requireNonNull(table, "table");
        this.name = Objects.requireNonNull(name, "name");
        this.sqlType = Objects.requireNonNull(sqlType, "sqlType");
        this.nullable = nullable;
        boolean enumTextStorage = javaType.isEnum()
                && (sqlType == SqlType.VARCHAR || sqlType == SqlType.TEXT
                || sqlType == SqlType.INTEGER || sqlType == SqlType.SMALLINT);
        if (!enumTextStorage && !sqlType.javaType().isAssignableFrom(javaType)) {
            throw new IllegalArgumentException(sqlType + " does not store " + javaType.getTypeName());
        }
    }

    public Table table() {
        return table;
    }

    public String name() {
        return name;
    }

    public SqlType sqlType() {
        return sqlType;
    }

    public boolean nullable() {
        return nullable;
    }

    public boolean generated() {
        return table.generated(this);
    }

    public boolean hasDefault() {
        return table.hasDefault(this);
    }

    public Excluded<T> excluded() {
        return Excluded.of(this);
    }

    Column<T> rebind(Table target) {
        return new Column<>(target, name, javaType(), sqlType, nullable);
    }
}
