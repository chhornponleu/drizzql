package dev.drizzql.repository;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.Table;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class RepositoryMapping<T> {
    private final Class<T> entityClass;
    private final Table table;
    private final Key primaryKey;
    private final Set<Column<?>> generatedColumns;
    private final Set<Column<?>> defaultedColumns;
    private final Map<String, Column<?>> propertyColumns;
    private final Set<String> ignoredProperties;

    private RepositoryMapping(
            Class<T> entityClass,
            Table table,
            Key primaryKey,
            Set<Column<?>> generatedColumns,
            Set<Column<?>> defaultedColumns,
            Map<String, Column<?>> propertyColumns,
            Set<String> ignoredProperties) {
        this.entityClass = Objects.requireNonNull(entityClass, "entityClass");
        this.table = Objects.requireNonNull(table, "table");
        this.primaryKey = primaryKey;
        this.generatedColumns = Set.copyOf(generatedColumns);
        this.defaultedColumns = Set.copyOf(defaultedColumns);
        this.propertyColumns = Map.copyOf(propertyColumns);
        this.ignoredProperties = Set.copyOf(ignoredProperties);
        if (table.alias() != null) {
            throw new IllegalArgumentException("A repository must be bound to an original table, not an alias");
        }
    }

    public static <T> RepositoryMapping<T> of(Class<T> entityClass, Table table) {
        return new RepositoryMapping<>(
                entityClass, table, null, Set.of(), Set.of(), Map.of(), Set.of());
    }

    public RepositoryMapping<T> primaryKey(Key key) {
        validateKey(Objects.requireNonNull(key, "key"));
        return new RepositoryMapping<>(
                entityClass, table, key, generatedColumns, defaultedColumns,
                propertyColumns, ignoredProperties);
    }

    public RepositoryMapping<T> generated(Column<?>... columns) {
        Set<Column<?>> next = new LinkedHashSet<>(generatedColumns);
        addColumns(next, Objects.requireNonNull(columns, "columns"), "generated");
        return new RepositoryMapping<>(
                entityClass, table, primaryKey, next, defaultedColumns,
                propertyColumns, ignoredProperties);
    }

    public RepositoryMapping<T> defaulted(Column<?>... columns) {
        Set<Column<?>> next = new LinkedHashSet<>(defaultedColumns);
        addColumns(next, Objects.requireNonNull(columns, "columns"), "defaulted");
        return new RepositoryMapping<>(
                entityClass, table, primaryKey, generatedColumns, next,
                propertyColumns, ignoredProperties);
    }

    public RepositoryMapping<T> column(String property, Column<?> column) {
        String checkedProperty = normalizeProperty(
                Objects.requireNonNull(property, "property"));
        Column<?> checkedColumn = validateColumn(
                Objects.requireNonNull(column, "column"), "mapped");
        Map<String, Column<?>> next = new LinkedHashMap<>(propertyColumns);
        if (next.putIfAbsent(checkedProperty, checkedColumn) != null) {
            throw new IllegalArgumentException("Property " + property + " is already mapped");
        }
        if (next.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(checkedProperty))
                .anyMatch(entry -> entry.getValue() == checkedColumn)) {
            throw new IllegalArgumentException("Column " + checkedColumn.name()
                    + " is already mapped to another property");
        }
        return new RepositoryMapping<>(
                entityClass, table, primaryKey, generatedColumns, defaultedColumns,
                next, ignoredProperties);
    }

    public RepositoryMapping<T> ignore(String... properties) {
        Set<String> next = new LinkedHashSet<>(ignoredProperties);
        for (String property : Objects.requireNonNull(properties, "properties")) {
            next.add(normalizeProperty(Objects.requireNonNull(property, "property")));
        }
        return new RepositoryMapping<>(
                entityClass, table, primaryKey, generatedColumns, defaultedColumns,
                propertyColumns, next);
    }

    public Class<T> entityClass() {
        return entityClass;
    }

    public Table table() {
        return table;
    }

    Class<T> entityType() {
        return entityClass;
    }

    Key configuredPrimaryKey() {
        return primaryKey;
    }

    Set<Column<?>> configuredGeneratedColumns() {
        return generatedColumns;
    }

    Set<Column<?>> configuredDefaultedColumns() {
        return defaultedColumns;
    }

    Map<String, Column<?>> configuredPropertyColumns() {
        return propertyColumns;
    }

    Set<String> configuredIgnoredProperties() {
        return ignoredProperties;
    }

    private void addColumns(Set<Column<?>> destination, Column<?>[] columns, String role) {
        Arrays.stream(columns)
                .map(column -> validateColumn(column, role))
                .forEach(destination::add);
    }

    private Column<?> validateColumn(Column<?> column, String role) {
        if (column == null || column.table() != table) {
            throw new IllegalArgumentException(role + " column must belong to table " + table.name());
        }
        return column;
    }

    private void validateKey(Key key) {
        if (key.table() != table) {
            throw new IllegalArgumentException(
                    "Primary key must belong to table " + table.name());
        }
    }

    private static String normalizeProperty(String property) {
        String value = Objects.requireNonNull(property, "property");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Property name must not be blank");
        }
        return value.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
