package dev.drizzql.kit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class SchemaKitTest {
    @TempDir
    Path temporaryDirectory;

    private SQLiteDataSource dataSource;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("schema.sqlite"));
        dataSource.setEnforceForeignKeys(true);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE kit_tasks (
                      id INTEGER PRIMARY KEY NOT NULL,
                      title TEXT NOT NULL
                    )
                    """);
            statement.execute("INSERT INTO kit_tasks(id, title) VALUES (1, 'seeded')");
        }
    }

    @Test
    void generatesAppliesAndThenProducesEmptyDiffForPopulatedDatabase() throws Exception {
        SchemaKit kit = new SchemaKit(dataSource, nullableSchema(), Dialects.SQLITE);

        MigrationPlan first = kit.generate();

        assertEquals(2, first.statements().size());
        assertTrue(first.reviewItems().isEmpty());
        apply(first);
        assertEquals(List.of(), kit.check());
        assertTrue(kit.generate().isEmpty());
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT title FROM kit_tasks WHERE id = 1")) {
            assertTrue(result.next());
            assertEquals("seeded", result.getString(1));
        }
    }

    @Test
    void identifiesStructuralDriftWithoutWriting() throws Exception {
        SchemaChecker checker = new SchemaChecker(
                dataSource,
                nullableSchema(),
                Dialects.SQLITE);

        List<SchemaDrift> drift = checker.check();

        assertTrue(drift.stream().anyMatch(item ->
                item.kind() == SchemaDrift.Kind.STRUCTURAL
                        && item.object().equals("kit_tasks.note")));
        assertTrue(drift.stream().anyMatch(item -> item.object().equals("kit_tasks_note_idx")));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT count(*) FROM pragma_table_info('kit_tasks') WHERE name = 'note'")) {
            result.next();
            assertEquals(0, result.getInt(1));
        }
    }

    @Test
    void flagsRenamesDestructiveChangesAndUnsupportedObjectsForReview() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE kit_tasks ADD COLUMN old_note TEXT");
            statement.execute("""
                    CREATE TRIGGER kit_tasks_title_guard
                    AFTER INSERT ON kit_tasks
                    BEGIN
                      SELECT CASE WHEN NEW.title IS NULL THEN RAISE(ABORT, 'missing title') END;
                    END
                    """);
        }

        MigrationPlan plan = new SchemaKit(dataSource, nullableSchema(), Dialects.SQLITE).generate();

        assertTrue(plan.reviewItems().stream()
                .anyMatch(item -> item.kind() == ReviewItem.Kind.AMBIGUOUS_RENAME));
        assertTrue(plan.reviewItems().stream()
                .anyMatch(item -> item.kind() == ReviewItem.Kind.UNSUPPORTED_OBJECT));
        assertTrue(plan.statements().isEmpty());
    }

    @Test
    void requiresReviewBeforeAddingANonNullColumn() throws Exception {
        SchemaDefinition definition = SchemaDefinition.builder()
                .table(NonNullKitTasks.TABLE)
                .index(
                        "kit_tasks_note_idx",
                        NonNullKitTasks.TABLE,
                        false,
                        NonNullKitTasks.NOTE)
                .build();

        MigrationPlan plan = new SchemaKit(dataSource, definition, Dialects.SQLITE).generate();

        assertTrue(plan.reviewItems().stream()
                .anyMatch(item -> item.kind() == ReviewItem.Kind.DESTRUCTIVE
                        && item.object().equals("kit_tasks.note")));
        assertFalse(plan.statements().stream()
                .anyMatch(statement -> statement.contains("ADD COLUMN") && statement.contains("note")));
    }

    private static SchemaDefinition nullableSchema() {
        return SchemaDefinition.builder()
                .table(NullableKitTasks.TABLE)
                .index(
                        "kit_tasks_note_idx",
                        NullableKitTasks.TABLE,
                        false,
                        NullableKitTasks.NOTE)
                .build();
    }

    private void apply(MigrationPlan plan) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : plan.statements()) {
                statement.execute(sql);
            }
        }
    }

    static class NullableKitTasks extends Table {
        static final NullableKitTasks TABLE = new NullableKitTasks();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final StringColumn NOTE = TABLE.note;

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final StringColumn note;
        private final Key key;

        NullableKitTasks() {
            super("kit_tasks");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            note = varcharColumn("note", true);
            key = primaryKey(id);
        }
    }

    static final class NonNullKitTasks extends Table {
        static final NonNullKitTasks TABLE = new NonNullKitTasks();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final StringColumn NOTE = TABLE.note;

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final StringColumn note;
        private final Key key;

        NonNullKitTasks() {
            super("kit_tasks");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            note = varcharColumn("note", false);
            key = primaryKey(id);
        }
    }
}
