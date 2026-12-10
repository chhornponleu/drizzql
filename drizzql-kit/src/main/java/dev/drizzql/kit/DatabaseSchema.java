package dev.drizzql.kit;

import dev.drizzql.schema.SqlType;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record DatabaseSchema(
        Map<String, TableSnapshot> tables,
        List<UnsupportedObject> unsupportedObjects) {
    public DatabaseSchema {
        tables = Map.copyOf(tables);
        unsupportedObjects = List.copyOf(unsupportedObjects);
    }

    public record TableSnapshot(
            String schema,
            String name,
            Map<String, ColumnSnapshot> columns,
            List<String> primaryKey,
            List<IndexSnapshot> indexes,
            List<ForeignKeySnapshot> foreignKeys) {
        public TableSnapshot {
            Objects.requireNonNull(name, "name");
            columns = Map.copyOf(columns);
            primaryKey = List.copyOf(primaryKey);
            indexes = List.copyOf(indexes);
            foreignKeys = List.copyOf(foreignKeys);
        }
    }

    public record ColumnSnapshot(
            String name,
            SqlType sqlType,
            boolean nullable,
            String defaultValue) {
    }

    public record IndexSnapshot(String name, List<String> columns, boolean unique) {
        public IndexSnapshot {
            columns = List.copyOf(columns);
        }
    }

    public record ForeignKeySnapshot(String name, List<String> sourceColumns, String targetTable,
                                     List<String> targetColumns) {
        public ForeignKeySnapshot {
            sourceColumns = List.copyOf(sourceColumns);
            targetColumns = List.copyOf(targetColumns);
        }
    }

    public record UnsupportedObject(String objectType, String name, String table) {
    }
}
