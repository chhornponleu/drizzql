package dev.drizzql.schema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class Table {
    private final String schema;
    private final String name;
    private final String alias;
    private final Table root;
    private final Map<String, Column<?>> columns = new LinkedHashMap<>();
    private final List<Column<?>> columnList = new ArrayList<>();
    private final Set<Column<?>> generatedColumns = Collections.newSetFromMap(
            new java.util.IdentityHashMap<>());
    private final Set<Column<?>> defaultedColumns = Collections.newSetFromMap(
            new java.util.IdentityHashMap<>());
    private Key primaryKey;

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

    public final Key primaryKey() {
        if (primaryKey == null) {
            throw new IllegalStateException("Table " + name + " does not declare a primary key");
        }
        return primaryKey;
    }

    public final boolean hasPrimaryKey() {
        return primaryKey != null;
    }

    public final Table as(String alias) {
        String checked = requireIdentifier(alias, "alias");
        if (root != this) {
            throw new IllegalStateException("Alias an original table, not another alias");
        }
        Table aliasTable = new Table(schema, name, checked, root);
        for (Column<?> column : columnList) {
            aliasTable.rebind(column);
            Column<?> rebound = aliasTable.columns.get(column.name());
            if (generatedColumns.contains(column)) {
                aliasTable.generatedColumns.add(rebound);
            }
            if (defaultedColumns.contains(column)) {
                aliasTable.defaultedColumns.add(rebound);
            }
        }
        if (primaryKey != null) {
            List<Column<?>> reboundKey = new ArrayList<>(primaryKey.columns().size());
            for (Column<?> column : primaryKey.columns()) {
                reboundKey.add(aliasTable.columns.get(column.name()));
            }
            aliasTable.primaryKey = new Key(reboundKey);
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

    protected final ComparableColumn<Long> generatedBigintColumn(String name) {
        return markGenerated(bigintColumn(name, false));
    }

    protected final StringColumn varcharColumn(String name, boolean nullable) {
        return register(new StringColumn(this, checkedColumnName(name), SqlType.VARCHAR, nullable));
    }

    protected final Column<java.time.Instant> timestampColumn(String name, boolean nullable) {
        return register(new Column<>(this, checkedColumnName(name), java.time.Instant.class, SqlType.TIMESTAMP, nullable));
    }

    protected final Column<java.time.Instant> defaultedTimestampColumn(String name) {
        return markDefaulted(timestampColumn(name, false));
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

    protected final Key primaryKey(Column<?>... columns) {
        if (primaryKey != null) {
            throw new IllegalStateException("Table " + name + " already declares a primary key");
        }
        if (columns == null || columns.length == 0) {
            throw new IllegalArgumentException("A primary key must contain at least one column");
        }
        Key key = Key.of(columns);
        if (key.table() != this) {
            throw new IllegalArgumentException("Primary key columns must belong to table " + name);
        }
        primaryKey = key;
        return key;
    }

    protected final <T, C extends Column<T>> C markGenerated(C column) {
        requireOwned(column);
        generatedColumns.add(column);
        return column;
    }

    protected final <T, C extends Column<T>> C markDefaulted(C column) {
        requireOwned(column);
        defaultedColumns.add(column);
        return column;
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

    private void requireOwned(Column<?> column) {
        if (column == null || column.table() != this) {
            throw new IllegalArgumentException("Column must belong to table " + name);
        }
    }

    boolean generated(Column<?> column) {
        requireOwned(column);
        return generatedColumns.contains(column);
    }

    boolean hasDefault(Column<?> column) {
        requireOwned(column);
        return defaultedColumns.contains(column);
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
