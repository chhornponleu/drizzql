package dev.drizzql.kit;

import dev.drizzql.schema.Column;
import dev.drizzql.schema.SqlType;
import dev.drizzql.sql.Dialect;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import javax.sql.DataSource;

public final class MigrationGenerator {
    private final DataSource dataSource;
    private final SchemaDefinition expected;
    private final Dialect dialect;

    public MigrationGenerator(DataSource dataSource, SchemaDefinition expected, Dialect dialect) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.expected = Objects.requireNonNull(expected, "expected");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
    }

    public MigrationPlan generate() throws SQLException {
        DatabaseSchema actual = new JdbcSchemaReader(dataSource, dialect).read(expected);
        List<String> statements = new ArrayList<>();
        List<ReviewItem> reviewItems = new ArrayList<>();

        for (SchemaDefinition.ManagedTable managed : expected.tables()) {
            String key = SchemaDefinition.normalize(managed.table().name());
            DatabaseSchema.TableSnapshot live = actual.tables().get(key);
            if (live == null) {
                statements.add(createTable(managed));
                for (SchemaDefinition.IndexDefinition index : managed.indexes()) {
                    statements.add(createIndex(managed.table().name(), index));
                }
                continue;
            }
            boolean ambiguousRename = addAmbiguousRenameReview(managed, live, reviewItems);
            if (!ambiguousRename) {
                addMissingColumns(managed, live, statements, reviewItems);
                addMissingIndexes(managed, live, statements);
            }
            addKeyReviews(managed, live, reviewItems);
            addForeignKeyReviews(managed, live, reviewItems);
            if (!ambiguousRename) {
                addDestructiveReviews(managed, live, reviewItems);
            }
        }
        for (DatabaseSchema.UnsupportedObject object : actual.unsupportedObjects()) {
            reviewItems.add(new ReviewItem(
                    ReviewItem.Kind.UNSUPPORTED_OBJECT,
                    object.name(),
                    "Review unmanaged " + object.objectType() + " on " + object.table()));
        }
        return new MigrationPlan(statements, reviewItems);
    }

    private void addMissingColumns(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<String> statements,
            List<ReviewItem> reviewItems) {
        for (Column<?> column : managed.table().columns()) {
            DatabaseSchema.ColumnSnapshot liveColumn =
                    live.columns().get(SchemaDefinition.normalize(column.name()));
            if (liveColumn == null) {
                String object = managed.table().name() + "." + column.name();
                if (column.nullable()) {
                    statements.add("ALTER TABLE " + tableName(managed.table())
                            + " ADD COLUMN " + quote(column.name()) + " " + sqlType(column.sqlType())
                            + " NULL");
                } else {
                    reviewItems.add(new ReviewItem(
                            ReviewItem.Kind.DESTRUCTIVE,
                            object,
                            "Adding a non-null column to a populated table requires an explicit reviewed migration"));
                }
                continue;
            }
            if (!SchemaChecker.equivalentType(column.sqlType(), liveColumn.sqlType(), dialect)
                    || column.nullable() != liveColumn.nullable()) {
                ReviewItem.Kind kind = dialect.id().equals("sqlite")
                        ? ReviewItem.Kind.TABLE_REBUILD
                        : ReviewItem.Kind.TYPE_CHANGE;
                reviewItems.add(new ReviewItem(
                        kind,
                        managed.table().name() + "." + column.name(),
                        "Expected " + column.sqlType() + "/nullable=" + column.nullable()
                                + " but live schema has " + liveColumn.sqlType()
                                + "/nullable=" + liveColumn.nullable()));
            }
        }
    }

    private void addMissingIndexes(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<String> statements) {
        for (SchemaDefinition.IndexDefinition expected : managed.indexes()) {
            boolean exists = live.indexes().stream()
                    .anyMatch(index -> index.columns().stream().map(String::toLowerCase).toList()
                            .equals(expected.columns().stream()
                                    .map(Column::name).map(String::toLowerCase).toList())
                            && index.unique() == expected.unique());
            if (!exists) {
                statements.add(createIndex(managed.table().name(), expected));
            }
        }
    }

    private void addKeyReviews(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<ReviewItem> reviewItems) {
        List<String> expectedPrimary = managed.primaryKey().columns().stream()
                .map(Column::name)
                .map(String::toLowerCase)
                .toList();
        List<String> livePrimary = live.primaryKey().stream()
                .map(String::toLowerCase)
                .toList();
        if (!expectedPrimary.equals(livePrimary)) {
            reviewItems.add(new ReviewItem(
                    dialect.id().equals("sqlite")
                            ? ReviewItem.Kind.TABLE_REBUILD
                            : ReviewItem.Kind.DESTRUCTIVE,
                    managed.table().name() + ".primaryKey",
                    "Changing primary keys requires an explicit reviewed migration"));
        }
    }

    private void addDestructiveReviews(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<ReviewItem> reviewItems) {
        Set<String> expected = managed.table().columns().stream()
                .map(Column::name)
                .map(String::toLowerCase)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(live.columns().keySet());
        Set<String> extra = live.columns().keySet().stream()
                .filter(name -> !expected.contains(name))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String extraColumn : extra) {
            reviewItems.add(new ReviewItem(
                    dialect.id().equals("sqlite")
                            ? ReviewItem.Kind.TABLE_REBUILD
                            : ReviewItem.Kind.DESTRUCTIVE,
                    managed.table().name() + "." + extraColumn,
                    "Dropping an unmanaged live column requires an explicit reviewed migration"));
        }
    }

    private void addForeignKeyReviews(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<ReviewItem> reviewItems) {
        for (dev.drizzql.schema.ForeignKey expected : managed.foreignKeys()) {
            boolean exists = live.foreignKeys().stream().anyMatch(actual ->
                    actual.sourceColumns().stream().map(String::toLowerCase).toList()
                            .equals(expected.source().columns().stream()
                                    .map(Column::name).map(String::toLowerCase).toList())
                            && actual.targetTable().equalsIgnoreCase(expected.target().table().name())
                            && actual.targetColumns().stream().map(String::toLowerCase).toList()
                                    .equals(expected.target().columns().stream()
                                            .map(Column::name).map(String::toLowerCase).toList()));
            if (!exists) {
                reviewItems.add(new ReviewItem(
                        ReviewItem.Kind.DESTRUCTIVE,
                        managed.table().name(),
                        "Adding or changing a foreign key requires an explicit reviewed migration"));
            }
        }
    }

    private boolean addAmbiguousRenameReview(
            SchemaDefinition.ManagedTable managed,
            DatabaseSchema.TableSnapshot live,
            List<ReviewItem> reviewItems) {
        Set<String> expected = managed.table().columns().stream()
                .map(Column::name)
                .map(String::toLowerCase)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(live.columns().keySet());
        Set<String> extra = live.columns().keySet().stream()
                .filter(name -> !expected.contains(name))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (missing.size() != 1 || extra.size() != 1) {
            return false;
        }
        reviewItems.add(new ReviewItem(
                ReviewItem.Kind.AMBIGUOUS_RENAME,
                managed.table().name(),
                "Possible rename " + extra.iterator().next() + " -> " + missing.iterator().next()
                        + "; confirm intent with an explicit migration"));
        return true;
    }

    private String createTable(SchemaDefinition.ManagedTable managed) {
        StringBuilder sql = new StringBuilder("CREATE TABLE ")
                .append(tableName(managed.table()))
                .append(" (");
        for (int index = 0; index < managed.table().columns().size(); index++) {
            if (index > 0) {
                sql.append(", ");
            }
            Column<?> column = managed.table().columns().get(index);
            sql.append(quote(column.name())).append(' ').append(sqlType(column.sqlType()));
            sql.append(column.nullable() ? " NULL" : " NOT NULL");
        }
        if (!managed.primaryKey().columns().isEmpty()) {
            sql.append(", PRIMARY KEY (");
            for (int index = 0; index < managed.primaryKey().columns().size(); index++) {
                if (index > 0) {
                    sql.append(", ");
                }
                sql.append(quote(managed.primaryKey().columns().get(index).name()));
            }
            sql.append(')');
        }
        for (dev.drizzql.schema.ForeignKey foreignKey : managed.foreignKeys()) {
            sql.append(", FOREIGN KEY (")
                    .append(foreignKey.source().columns().stream()
                            .map(Column::name).map(this::quote)
                            .collect(Collectors.joining(", ")))
                    .append(") REFERENCES ")
                    .append(tableName(foreignKey.target().table()))
                    .append(" (")
                    .append(foreignKey.target().columns().stream()
                            .map(Column::name).map(this::quote)
                            .collect(Collectors.joining(", ")))
                    .append(')');
        }
        return sql.append(')').toString();
    }

    private String createIndex(String table, SchemaDefinition.IndexDefinition index) {
        return "CREATE " + (index.unique() ? "UNIQUE " : "") + "INDEX "
                + quote(index.name()) + " ON " + quote(table) + " ("
                + index.columns().stream().map(Column::name).map(this::quote)
                        .collect(Collectors.joining(", "))
                + ")";
    }

    private String tableName(dev.drizzql.schema.Table table) {
        return (table.schema() == null ? "" : quote(table.schema()) + ".") + quote(table.name());
    }

    private String quote(String identifier) {
        return dialect.quoteIdentifier(identifier);
    }

    private String sqlType(SqlType type) {
        return switch (type) {
            case BOOLEAN -> dialect.id().equals("sqlite") ? "INTEGER" : "BOOLEAN";
            case SMALLINT -> "SMALLINT";
            case INTEGER -> "INTEGER";
            case BIGINT -> dialect.id().equals("sqlite") ? "INTEGER" : "BIGINT";
            case DECIMAL -> "DECIMAL(38, 18)";
            case REAL -> "REAL";
            case DOUBLE -> "DOUBLE PRECISION";
            case VARCHAR, TEXT -> dialect.id().equals("mysql") ? "VARCHAR(255)" : "TEXT";
            case BINARY -> dialect.id().equals("postgresql") ? "BYTEA" : "BLOB";
            case DATE -> "DATE";
            case TIME -> "TIME";
            case TIMESTAMP -> switch (dialect.id()) {
                case "postgresql" -> "TIMESTAMPTZ";
                case "mysql" -> "DATETIME(6)";
                default -> "INTEGER";
            };
            case UUID -> switch (dialect.id()) {
                case "postgresql" -> "UUID";
                case "mysql" -> "CHAR(36)";
                default -> "TEXT";
            };
            case JSONB -> dialect.id().equals("postgresql") ? "JSONB" : "TEXT";
        };
    }
}
