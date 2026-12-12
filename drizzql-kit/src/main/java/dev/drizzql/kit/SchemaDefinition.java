package dev.drizzql.kit;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ForeignKey;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.Table;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class SchemaDefinition {
    private final Map<String, ManagedTable> tables;

    private SchemaDefinition(Map<String, ManagedTable> tables) {
        Map<String, ManagedTable> copy = new LinkedHashMap<>(tables);
        this.tables = Map.copyOf(copy);
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<ManagedTable> tables() {
        return List.copyOf(tables.values());
    }

    public ManagedTable table(String name) {
        return tables.get(normalize(name));
    }

    static String normalize(String name) {
        return name.toLowerCase();
    }

    public record ManagedTable(
            Table table,
            Key primaryKey,
            List<ForeignKey> foreignKeys,
            List<IndexDefinition> indexes) {
        public ManagedTable {
            Objects.requireNonNull(table, "table");
            Objects.requireNonNull(primaryKey, "primaryKey");
            if (primaryKey.table() != table) {
                throw new IllegalArgumentException("Primary key must use the managed table reference");
            }
            foreignKeys = List.copyOf(foreignKeys);
            indexes = List.copyOf(indexes);
        }
    }

    public record IndexDefinition(String name, List<Column<?>> columns, boolean unique) {
        public IndexDefinition {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("index name must not be blank");
            }
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("An index requires at least one column");
            }
            columns = List.copyOf(columns);
        }
    }

    public static final class Builder {
        private final Map<String, MutableTable> tables = new LinkedHashMap<>();

        public Builder table(Table table) {
            return table(table, table.primaryKey());
        }

        public Builder table(Table table, Key primaryKey) {
            String key = normalize(table.name());
            if (tables.containsKey(key)) {
                throw new IllegalArgumentException("Table " + table.name() + " is already managed");
            }
            tables.put(key, new MutableTable(table, primaryKey));
            return this;
        }

        public Builder foreignKey(ForeignKey foreignKey) {
            MutableTable table = mutable(foreignKey.source().table());
            table.foreignKeys.add(foreignKey);
            return this;
        }

        public Builder index(String name, Table table, boolean unique, Column<?>... columns) {
            MutableTable managed = mutable(table);
            managed.indexes.add(new IndexDefinition(name, List.of(columns), unique));
            return this;
        }

        public SchemaDefinition build() {
            if (tables.isEmpty()) {
                throw new IllegalStateException("A schema must manage at least one table");
            }
            Map<String, ManagedTable> result = new LinkedHashMap<>();
            tables.forEach((name, table) -> result.put(
                    name,
                    new ManagedTable(
                            table.table,
                            table.primaryKey,
                            table.foreignKeys,
                            table.indexes)));
            return new SchemaDefinition(result);
        }

        private MutableTable mutable(Table table) {
            MutableTable result = tables.get(normalize(table.name()));
            if (result == null || result.table != table) {
                throw new IllegalArgumentException("Table " + table.name() + " is not registered");
            }
            return result;
        }
    }

    private static final class MutableTable {
        private final Table table;
        private final Key primaryKey;
        private final List<ForeignKey> foreignKeys = new ArrayList<>();
        private final List<IndexDefinition> indexes = new ArrayList<>();

        private MutableTable(Table table, Key primaryKey) {
            this.table = Objects.requireNonNull(table, "table");
            this.primaryKey = Objects.requireNonNull(primaryKey, "primaryKey");
            if (primaryKey.table() != table) {
                throw new IllegalArgumentException("Primary key must belong to its table");
            }
        }
    }
}
