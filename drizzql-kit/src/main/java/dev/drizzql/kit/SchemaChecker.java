package dev.drizzql.kit;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import javax.sql.DataSource;

public final class SchemaChecker {
    private final SchemaDefinition expected;
    private final JdbcSchemaReader reader;
    private final Dialect dialect;

    public SchemaChecker(DataSource dataSource, SchemaDefinition expected, Dialect dialect) {
        this.expected = Objects.requireNonNull(expected, "expected");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.reader = new JdbcSchemaReader(dataSource, dialect);
    }

    public List<SchemaDrift> check() throws SQLException {
        return compare(expected, reader.read(expected), dialect);
    }

    static List<SchemaDrift> compare(
            SchemaDefinition expected,
            DatabaseSchema actual,
            Dialect dialect) {
        List<SchemaDrift> result = new ArrayList<>();
        for (SchemaDefinition.ManagedTable managed : expected.tables()) {
            String tableKey = SchemaDefinition.normalize(managed.table().name());
            DatabaseSchema.TableSnapshot live = actual.tables().get(tableKey);
            String tableName = managed.table().name();
            if (live == null) {
                result.add(structural(tableName, "Managed table is missing"));
                continue;
            }
            Set<String> expectedColumns = managed.table().columns().stream()
                    .map(column -> SchemaDefinition.normalize(column.name()))
                    .collect(Collectors.toSet());
            for (Column<?> column : managed.table().columns()) {
                DatabaseSchema.ColumnSnapshot liveColumn =
                        live.columns().get(SchemaDefinition.normalize(column.name()));
                String qualified = tableName + "." + column.name();
                if (liveColumn == null) {
                    result.add(structural(qualified, "Column is missing"));
                } else {
                    if (!equivalentType(column.sqlType(), liveColumn.sqlType(), dialect)) {
                        result.add(structural(qualified, "Expected " + column.sqlType()
                                + " but found " + liveColumn.sqlType()));
                    }
                    if (column.nullable() != liveColumn.nullable()) {
                        result.add(structural(qualified, "Expected nullable=" + column.nullable()
                                + " but found " + liveColumn.nullable()));
                    }
                }
            }
            for (String liveColumn : live.columns().keySet()) {
                if (!expectedColumns.contains(liveColumn)) {
                    result.add(structural(tableName + "." + liveColumn, "Unmanaged column exists"));
                }
            }

            List<String> expectedPrimary = managed.primaryKey().columns().stream()
                    .map(Column::name)
                    .map(String::toLowerCase)
                    .toList();
            List<String> livePrimary = live.primaryKey().stream().map(String::toLowerCase).toList();
            if (!expectedPrimary.equals(livePrimary)) {
                result.add(structural(tableName + ".primaryKey",
                        "Expected " + expectedPrimary + " but found " + livePrimary));
            }

            for (dev.drizzql.schema.ForeignKey foreignKey : managed.foreignKeys()) {
                boolean present = live.foreignKeys().stream().anyMatch(liveForeign ->
                        liveForeign.sourceColumns().stream().map(String::toLowerCase).toList()
                                .equals(foreignKey.source().columns().stream()
                                        .map(Column::name).map(String::toLowerCase).toList())
                                && liveForeign.targetTable().equalsIgnoreCase(
                                        foreignKey.target().table().name())
                                && liveForeign.targetColumns().stream().map(String::toLowerCase).toList()
                                        .equals(foreignKey.target().columns().stream()
                                                .map(Column::name).map(String::toLowerCase).toList()));
                if (!present) {
                    result.add(structural(tableName + "." + foreignKey.source().table().name(),
                            "Foreign key is missing"));
                }
            }

            for (SchemaDefinition.IndexDefinition expectedIndex : managed.indexes()) {
                List<String> expectedIndexColumns = expectedIndex.columns().stream()
                        .map(Column::name)
                        .map(String::toLowerCase)
                        .toList();
                boolean present = live.indexes().stream()
                        .anyMatch(index -> index.columns().stream().map(String::toLowerCase).toList()
                                .equals(expectedIndexColumns)
                                && index.unique() == expectedIndex.unique());
                if (!present) {
                    result.add(structural(expectedIndex.name(), "Index is missing"));
                }
            }
            for (DatabaseSchema.IndexSnapshot liveIndex : live.indexes()) {
                if (liveIndex.name().toLowerCase().startsWith("sqlite_autoindex")) {
                    continue;
                }
                boolean managedIndex = managed.indexes().stream()
                        .anyMatch(index -> index.name().equalsIgnoreCase(liveIndex.name()));
                boolean primaryBackingIndex = liveIndex.columns().stream()
                        .map(String::toLowerCase)
                        .toList()
                        .equals(livePrimary);
                if (!managedIndex && !primaryBackingIndex) {
                    result.add(new SchemaDrift(
                            SchemaDrift.Kind.UNSUPPORTED_OBJECT,
                            liveIndex.name(),
                            "Live index is not managed"));
                }
            }
        }
        for (DatabaseSchema.UnsupportedObject object : actual.unsupportedObjects()) {
            result.add(new SchemaDrift(
                    SchemaDrift.Kind.UNSUPPORTED_OBJECT,
                    object.name(),
                    "Unmanaged " + object.objectType() + " on " + object.table()));
        }
        return List.copyOf(result);
    }

    static boolean equivalentType(SqlType expected, SqlType actual, Dialect dialect) {
        if (expected == actual) {
            return true;
        }
        if ((expected == SqlType.VARCHAR || expected == SqlType.TEXT)
                && (actual == SqlType.VARCHAR || actual == SqlType.TEXT)) {
            return true;
        }
        if (dialect.id().equals("sqlite")) {
            if (expected == SqlType.BIGINT && actual == SqlType.INTEGER) {
                return true;
            }
            if (expected == SqlType.UUID && actual == SqlType.TEXT) {
                return true;
            }
            if (expected == SqlType.TIMESTAMP && actual == SqlType.INTEGER) {
                return true;
            }
        }
        if (!dialect.id().equals("postgresql")
                && expected == SqlType.UUID
                && actual == SqlType.TEXT) {
            return true;
        }
        return false;
    }

    private static SchemaDrift structural(String object, String message) {
        return new SchemaDrift(SchemaDrift.Kind.STRUCTURAL, object, message);
    }
}
