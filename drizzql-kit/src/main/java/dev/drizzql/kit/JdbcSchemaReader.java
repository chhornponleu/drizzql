package dev.drizzql.kit;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.ForeignKey;
import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

public final class JdbcSchemaReader {
    private final DataSource dataSource;
    private final Dialect dialect;

    public JdbcSchemaReader(DataSource dataSource, Dialect dialect) {
        this.dataSource = dataSource;
        this.dialect = dialect;
    }

    public DatabaseSchema read(SchemaDefinition expected) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            Map<String, DatabaseSchema.TableSnapshot> tables = new LinkedHashMap<>();
            for (SchemaDefinition.ManagedTable managed : expected.tables()) {
                String schema = managed.table().schema();
                String tableName = managed.table().name();
                DatabaseSchema.TableSnapshot table = readTable(metadata, schema, tableName);
                if (table != null) {
                    tables.put(SchemaDefinition.normalize(tableName), table);
                }
            }
            List<DatabaseSchema.UnsupportedObject> unsupported =
                    readUnsupportedSqliteObjects(connection, expected);
            return new DatabaseSchema(tables, unsupported);
        }
    }

    private DatabaseSchema.TableSnapshot readTable(
            DatabaseMetaData metadata,
            String schema,
            String table) throws SQLException {
        String catalog = null;
        String schemaPattern = schema;
        if (!tableExists(metadata, catalog, schemaPattern, table)) {
            return null;
        }
        Map<String, DatabaseSchema.ColumnSnapshot> columns = new LinkedHashMap<>();
        try (ResultSet result = metadata.getColumns(catalog, schemaPattern, table, null)) {
            while (result.next()) {
                String name = result.getString("COLUMN_NAME");
                columns.put(
                        SchemaDefinition.normalize(name),
                        new DatabaseSchema.ColumnSnapshot(
                                name,
                                normalizeType(result.getInt("DATA_TYPE"), result.getString("TYPE_NAME")),
                                result.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls,
                                normalizeDefault(result.getString("COLUMN_DEF"))));
            }
        }

        Map<Integer, String> primaryKeyPositions = new LinkedHashMap<>();
        try (ResultSet result = metadata.getPrimaryKeys(catalog, schemaPattern, table)) {
            while (result.next()) {
                primaryKeyPositions.put(result.getInt("KEY_SEQ"), result.getString("COLUMN_NAME"));
            }
        }
        List<String> primaryKey = primaryKeyPositions.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .toList();

        Map<String, IndexBuilder> indexes = new LinkedHashMap<>();
        try (ResultSet result = metadata.getIndexInfo(catalog, schemaPattern, table, false, false)) {
            while (result.next()) {
                if (result.getInt("TYPE") == DatabaseMetaData.tableIndexStatistic) {
                    continue;
                }
                String name = result.getString("INDEX_NAME");
                if (name == null) {
                    continue;
                }
                boolean nonUnique = result.getBoolean("NON_UNIQUE");
                IndexBuilder builder = indexes.computeIfAbsent(
                        name, ignored -> new IndexBuilder(nonUnique));
                builder.columns.put(
                        result.getInt("ORDINAL_POSITION"),
                        result.getString("COLUMN_NAME"));
            }
        }
        List<DatabaseSchema.IndexSnapshot> indexSnapshots = indexes.entrySet().stream()
                .map(entry -> entry.getValue().snapshot(entry.getKey()))
                .toList();

        Map<String, ForeignKeyBuilder> foreignKeys = new LinkedHashMap<>();
        try (ResultSet result = metadata.getImportedKeys(catalog, schemaPattern, table)) {
            while (result.next()) {
                String name = result.getString("FK_NAME");
                if (name == null) {
                    name = "fk_" + table + "_" + result.getString("PKTABLE_NAME");
                }
                String targetTable = result.getString("PKTABLE_NAME");
                ForeignKeyBuilder builder = foreignKeys.computeIfAbsent(
                        name, ignored -> new ForeignKeyBuilder(targetTable));
                builder.source.put(result.getInt("KEY_SEQ"), result.getString("FKCOLUMN_NAME"));
                foreignKeys.get(name).target.put(
                        result.getInt("KEY_SEQ"), result.getString("PKCOLUMN_NAME"));
            }
        }
        List<DatabaseSchema.ForeignKeySnapshot> foreignKeySnapshots = foreignKeys.entrySet().stream()
                .map(entry -> entry.getValue().snapshot(entry.getKey()))
                .toList();

        return new DatabaseSchema.TableSnapshot(
                schema,
                table,
                columns,
                primaryKey,
                indexSnapshots,
                foreignKeySnapshots);
    }

    private static boolean tableExists(
            DatabaseMetaData metadata,
            String catalog,
            String schema,
            String table) throws SQLException {
        try (ResultSet result = metadata.getTables(catalog, schema, table, new String[]{"TABLE"})) {
            return result.next();
        }
    }

    private List<DatabaseSchema.UnsupportedObject> readUnsupportedSqliteObjects(
            Connection connection,
            SchemaDefinition expected) throws SQLException {
        if (!dialect.id().equals("sqlite")) {
            return List.of();
        }
        List<DatabaseSchema.UnsupportedObject> result = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet objects = statement.executeQuery("""
                     SELECT type, name, tbl_name
                     FROM sqlite_master
                     WHERE type IN ('trigger', 'view')
                     ORDER BY type, name
                     """)) {
            while (objects.next()) {
                String table = objects.getString("tbl_name");
                if (expected.table(table) != null) {
                    result.add(new DatabaseSchema.UnsupportedObject(
                            objects.getString("type"),
                            objects.getString("name"),
                            table));
                }
            }
        }
        return result;
    }

    private static SqlType normalizeType(int jdbcType, String typeName) {
        String upper = typeName == null ? "" : typeName.toUpperCase();
        if (upper.contains("UUID")) {
            return SqlType.UUID;
        }
        if (upper.contains("JSONB")) {
            return SqlType.JSONB;
        }
        if (upper.contains("TIMESTAMPTZ")) {
            return SqlType.TIMESTAMP;
        }
        return switch (jdbcType) {
            case Types.BIT, Types.BOOLEAN -> SqlType.BOOLEAN;
            case Types.TINYINT, Types.SMALLINT -> SqlType.SMALLINT;
            case Types.INTEGER -> SqlType.INTEGER;
            case Types.BIGINT -> SqlType.BIGINT;
            case Types.NUMERIC, Types.DECIMAL -> SqlType.DECIMAL;
            case Types.REAL -> SqlType.REAL;
            case Types.FLOAT, Types.DOUBLE -> SqlType.DOUBLE;
            case Types.CHAR, Types.VARCHAR, Types.NVARCHAR, Types.LONGVARCHAR, Types.LONGNVARCHAR
                    -> SqlType.TEXT;
            case Types.BINARY, Types.VARBINARY, Types.LONGVARBINARY, Types.BLOB -> SqlType.BINARY;
            case Types.DATE -> SqlType.DATE;
            case Types.TIME -> SqlType.TIME;
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> SqlType.TIMESTAMP;
            default -> throw new IllegalArgumentException(
                    "Unsupported JDBC metadata type " + jdbcType + " (" + typeName + ")");
        };
    }

    private static String normalizeDefault(String value) {
        if (value == null) {
            return null;
        }
        return value.trim()
                .replaceAll("^\\(+|\\)+$", "")
                .replace('\'', '"')
                .toLowerCase();
    }

    private static final class IndexBuilder {
        private final boolean nonUnique;
        private final Map<Integer, String> columns = new LinkedHashMap<>();

        private IndexBuilder(boolean nonUnique) {
            this.nonUnique = nonUnique;
        }

        private DatabaseSchema.IndexSnapshot snapshot(String name) {
            return new DatabaseSchema.IndexSnapshot(
                    name,
                    columns.entrySet().stream()
                            .sorted(Map.Entry.comparingByKey())
                            .map(Map.Entry::getValue)
                            .toList(),
                    !nonUnique);
        }
    }

    private static final class ForeignKeyBuilder {
        private final String targetTable;
        private final Map<Integer, String> source = new LinkedHashMap<>();
        private final Map<Integer, String> target = new LinkedHashMap<>();

        private ForeignKeyBuilder(String targetTable) {
            this.targetTable = targetTable;
        }

        private DatabaseSchema.ForeignKeySnapshot snapshot(String name) {
            return new DatabaseSchema.ForeignKeySnapshot(
                    name,
                    source.entrySet().stream().sorted(Map.Entry.comparingByKey())
                            .map(Map.Entry::getValue).toList(),
                    targetTable,
                    target.entrySet().stream().sorted(Map.Entry.comparingByKey())
                            .map(Map.Entry::getValue).toList());
        }
    }
}
