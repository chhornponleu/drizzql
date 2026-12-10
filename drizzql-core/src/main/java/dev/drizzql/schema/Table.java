package dev.drizzql.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class Table {
    private final String schema;
    private final String name;
    private final String alias;
    private final Table root;
    private final Map<String, Column<?>> columns = new LinkedHashMap<>();
    private final List<Column<?>> columnList = new ArrayList<>();

    protected Table(String name) {
        this(null, name, null, null);
    }

    protected Table(String schema, String name) {
        this(schema, name, null, null);
    }

    private Table(String schema, String name, String alias, Table root) {
        this.schema = schema;
        this.name = Objects.requireNonNull(name, "name");
        this.alias = alias;
        this.root = root == null ? this : root;
    }

    public final String schema() {
        return schema;
    }

    public final String name() {
        return name;
    }

    public final String alias() {
        return alias;
    }

    public final String qualifier() {
        return alias == null ? name : alias;
    }

    public final List<Column<?>> columns() {
        return Collections.unmodifiableList(columnList);
    }

    public final Table as(String alias) {
        String checked = requireIdentifier(alias, "alias");
        if (root != this) {
            throw new IllegalStateException("Alias an original table, not another alias");
        }
        Table aliasTable = new Table(schema, name, checked, root);
        for (Column<?> column : columnList) {
            aliasTable.rebind(column);
        }
        return aliasTable;
    }

    @SuppressWarnings("unchecked")
    public final <T> Column<T> column(Column<T> original) {
        if (original == null) {
            throw new NullPointerException("original");
        }
        if (original.table().root != root) {
            throw new IllegalArgumentException(original + " does not belong to " + name);
        }
        Column<?> result = columns.get(original.name());
        if (result == null) {
            throw new IllegalArgumentException("Unknown column " + original.name() + " on " + name);
        }
        return (Column<T>) result;
    }

    protected final Column<Boolean> booleanColumn(String name, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), Boolean.class, SqlType.BOOLEAN, nullable));
    }

    protected final ComparableColumn<Short> smallintColumn(String name, boolean nullable) {
        return register(new ComparableColumn<>(this, checkedColumnName(name), Short.class, SqlType.SMALLINT, nullable));
    }

    protected final ComparableColumn<Integer> integerColumn(String name, boolean nullable) {
        return register(new ComparableColumn<>(this, checkedColumnName(name), Integer.class, SqlType.INTEGER, nullable));
    }

    protected final ComparableColumn<Long> bigintColumn(String name, boolean nullable) {
        return register(new ComparableColumn<>(this, checkedColumnName(name), Long.class, SqlType.BIGINT, nullable));
    }

    protected final StringColumn varcharColumn(String name, boolean nullable) {
        return register(new StringColumn(this, checkedColumnName(name), SqlType.VARCHAR, nullable));
    }

    protected final Column<java.time.Instant> timestampColumn(String name, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), java.time.Instant.class, SqlType.TIMESTAMP, nullable));
    }

    protected final Column<java.util.UUID> uuidColumn(String name, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), java.util.UUID.class, SqlType.UUID, nullable));
    }

    protected final <E extends Enum<E>> Column<E> enumColumn(String name, Class<E> javaType, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), javaType, SqlType.VARCHAR, nullable));
    }

    protected final Column<String> jsonbColumn(String name, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), String.class, SqlType.JSONB, nullable));
    }

    private void rebind(Column<?> source) {
        Column<?> rebound = source.rebind(this);
        register(rebound);
    }

    private <T extends Column<?>> T register(T column) {
        if (columns.putIfAbsent(column.name(), column) != null) {
            throw new IllegalArgumentException("Duplicate column " + column.name() + " on " + name);
        }
        columnList.add(column);
        return column;
    }

    private static String checkedColumnName(String name) {
        return requireIdentifier(name, "column");
    }

    private static String requireIdentifier(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        if (value.indexOf('"') >= 0 || value.indexOf('`') >= 0 || value.indexOf('.') >= 0) {
            throw new IllegalArgumentException(label + " is not a simple identifier: " + value);
        }
        return value;
    }
}
