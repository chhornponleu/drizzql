package dev.drizzql.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class JdbcExecutionTest {
    @TempDir
    Path temporaryDirectory;

    private SQLiteConnectionManager connections;
    private Drizzql db;

    @BeforeEach
    void setUp() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("tasks.sqlite"));
        connections = new SQLiteConnectionManager(dataSource);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE task_rows (
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      title TEXT NOT NULL,
                      status TEXT NOT NULL,
                      external_id TEXT NOT NULL,
                      created_at INTEGER NOT NULL,
                      optional_number INTEGER
                    )
                    """);
            statement.execute("PRAGMA foreign_keys = ON");
        }
        db = new Drizzql(connections, Dialects.SQLITE);
    }

    @Test
    void executesCrudAndMapsReorderedRecordColumnsWithCodecs() {
        UUID externalId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-03-01T12:34:56.789Z");
        long id = db.insertGeneratedKey(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "typed")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, externalId)
                        .set(TaskRows.CREATED_AT, createdAt)
                        .generatedKey(TaskRows.ID),
                TaskRows.ID);

        List<TaskRead> rows = db.select(
                Select.from(TaskRows.TABLE)
                        .select(TaskRows.TITLE)
                        .select(TaskRows.ID)
                        .select(TaskRows.STATUS)
                        .select(TaskRows.EXTERNAL_ID.as("externalId"))
                        .select(TaskRows.CREATED_AT.as("createdAt")),
                Records.mapper(TaskRead.class));

        assertEquals(List.of(new TaskRead("typed", id, TaskStatus.ACTIVE, externalId, createdAt)), rows);
        assertEquals(1, db.update(Update.table(TaskRows.TABLE)
                .set(TaskRows.TITLE, "updated")
                .where(TaskRows.ID.eq(id))));
        assertEquals("updated", db.select(
                        Select.from(TaskRows.TABLE).select(TaskRows.TITLE).where(TaskRows.ID.eq(id)),
                        (row, rowNumber) -> row.get(TaskRows.TITLE))
                .getFirst());
    }

    @Test
    void selectsAndReturnsRowsByRecordClassWithoutExplicitMapper() {
        UUID externalId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-11T08:00:00Z");
        ReturnedTask inserted = db.transaction(tx -> tx.insertReturning(
                        Insert.into(TaskRows.TABLE)
                                .set(TaskRows.TITLE, "returned")
                                .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                                .set(TaskRows.EXTERNAL_ID, externalId)
                                .set(TaskRows.CREATED_AT, createdAt)
                                .returning(
                                        TaskRows.TITLE,
                                        TaskRows.ID,
                                        TaskRows.STATUS,
                                        TaskRows.EXTERNAL_ID,
                                        TaskRows.CREATED_AT),
                        ReturnedTask.class)
                .getFirst());

        long scalarId = db.insertReturning(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "scalar id")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH)
                        .returning(TaskRows.ID),
                TaskRows.ID);
        List<TaskRead> selected = db.select(
                Select.from(TaskRows.TABLE)
                        .select(TaskRows.TITLE)
                        .select(TaskRows.ID)
                        .select(TaskRows.STATUS)
                        .select(TaskRows.EXTERNAL_ID.as("externalId"))
                        .select(TaskRows.CREATED_AT.as("createdAt"))
                        .where(TaskRows.ID.eq(inserted.id())),
                TaskRead.class);

        assertEquals("returned", inserted.title());
        assertEquals(inserted.id(), selected.getFirst().id());
        assertEquals(inserted.title(), selected.getFirst().title());
        assertTrue(scalarId > inserted.id());
    }

    @Test
    void transactionCommitsAndMakesHandleInvalidAfterCallback() {
        AtomicReference<Transaction> handle = new AtomicReference<>();

        String result = db.transaction(tx -> {
            handle.set(tx);
            insert(tx, "committed");
            return "done";
        });

        assertEquals("done", result);
        assertEquals(List.of("committed"), titles(db));
        assertThrows(IllegalStateException.class,
                () -> handle.get().select(
                        Select.from(TaskRows.TABLE).select(TaskRows.ID),
                        (row, rowNumber) -> row.valueAt(0)));
        assertEquals(connections.acquired.get(), connections.released.get());
        assertTrue(connections.restoredAutoCommit);
    }

    @Test
    void nestedFailureCanBeCaughtWhileOuterTransactionContinues() {
        db.transaction(outer -> {
            insert(outer, "before");
            assertThrows(IllegalStateException.class, () -> outer.transaction(inner -> {
                insert(inner, "inner");
                throw new IllegalStateException("inner failed");
            }));
            insert(outer, "after");
            return null;
        });

        assertEquals(List.of("before", "after"), titles(db));
    }

    @Test
    void escapingNestedFailureRollsBackTheWholeOuterTransaction() {
        assertThrows(IllegalStateException.class, () -> db.transaction(outer -> {
            insert(outer, "outer");
            return outer.transaction(inner -> {
                insert(inner, "inner");
                throw new IllegalStateException("escape");
            });
        }));

        assertEquals(List.of(), titles(db));
    }

    @Test
    void mapperSqlAndRecordFailuresStillReleaseConnections() {
        insert(db, "one");
        int balanceBefore = connections.acquired.get() - connections.released.get();

        assertThrows(MappingException.class,
                () -> db.select(Select.from(TaskRows.TABLE).select(TaskRows.ID, TaskRows.TITLE), (row, rowNumber) -> {
                    throw new MappingException("map failure");
                }));
        assertThrows(DataAccessException.class,
                () -> db.select(
                        Select.from(MissingTable.TABLE).select(MissingTable.ID),
                        (row, rowNumber) -> row.valueAt(0)));

        assertEquals(balanceBefore, connections.acquired.get() - connections.released.get());
    }

    @Test
    void recordMapperRejectsReorderedMissingDuplicateAndPrimitiveNullShapes() throws Exception {
        insert(db, "one");

        assertEquals("one", db.select(
                Select.from(TaskRows.TABLE).select(TaskRows.TITLE.as("name")).select(TaskRows.ID.as("value")),
                Records.mapper(Reordered.class)).getFirst().name());

        assertThrows(MappingException.class,
                () -> db.select(Select.from(TaskRows.TABLE).select(TaskRows.TITLE),
                        Records.mapper(Reordered.class)));
        assertThrows(MappingException.class,
                () -> db.select(Select.from(TaskRows.TABLE)
                                .select(TaskRows.ID.as("duplicate"))
                                .select(TaskRows.TITLE.as("duplicate")),
                        Records.mapper(Duplicate.class)));
        assertThrows(MappingException.class,
                () -> db.select(Select.from(TaskRows.TABLE).select(TaskRows.OPTIONAL_NUMBER.as("value")),
                        Records.mapper(Primitive.class)));
    }

    private static List<String> titles(Drizzql db) {
        return db.select(
                Select.from(TaskRows.TABLE).select(TaskRows.TITLE).orderBy(TaskRows.ID.asc()),
                (row, rowNumber) -> row.get(TaskRows.TITLE));
    }

    private static void insert(Drizzql db, String title) {
        db.insertGeneratedKey(insert(title), TaskRows.ID);
    }

    private static void insert(Transaction transaction, String title) {
        transaction.insertGeneratedKey(insert(title), TaskRows.ID);
    }

    private static Insert insert(String title) {
        return Insert.into(TaskRows.TABLE)
                .set(TaskRows.TITLE, title)
                .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                .set(TaskRows.CREATED_AT, Instant.EPOCH)
                .generatedKey(TaskRows.ID);
    }

    public record TaskRead(
            String title,
            long id,
            TaskStatus status,
            UUID externalId,
            Instant createdAt) {
    }

    public record ReturnedTask(
            String title,
            long id,
            TaskStatus status,
            UUID external_id,
            Instant created_at) {
    }

    public record Reordered(long value, String name) {
    }

    public record Duplicate(String duplicate) {
    }

    public record Primitive(int value) {
    }

    enum TaskStatus {
        ACTIVE,
        DONE
    }

    static final class TaskRows extends Table {
        static final TaskRows TABLE = new TaskRows();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final Column<TaskStatus> STATUS = TABLE.status;
        static final Column<UUID> EXTERNAL_ID = TABLE.externalId;
        static final Column<Instant> CREATED_AT = TABLE.createdAt;
        static final ComparableColumn<Integer> OPTIONAL_NUMBER = TABLE.optionalNumber;

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<TaskStatus> status;
        private final Column<UUID> externalId;
        private final Column<Instant> createdAt;
        private final ComparableColumn<Integer> optionalNumber;

        private TaskRows() {
            super("task_rows");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            status = enumColumn("status", TaskStatus.class, false);
            externalId = uuidColumn("external_id", false);
            createdAt = timestampColumn("created_at", false);
            optionalNumber = integerColumn("optional_number", true);
        }
    }

    static final class MissingTable extends Table {
        static final MissingTable TABLE = new MissingTable();
        static final ComparableColumn<Long> ID = TABLE.id;
        private final ComparableColumn<Long> id;

        MissingTable() {
            super("missing_table");
            id = bigintColumn("id", false);
        }
    }

    static final class SQLiteConnectionManager implements ConnectionManager {
        final SQLiteDataSource dataSource;
        final AtomicInteger acquired = new AtomicInteger();
        final AtomicInteger released = new AtomicInteger();
        volatile boolean restoredAutoCommit;

        SQLiteConnectionManager(SQLiteDataSource dataSource) {
            this.dataSource = dataSource;
        }

        @Override
        public Connection acquire() throws SQLException {
            Connection connection = dataSource.getConnection();
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
            }
            acquired.incrementAndGet();
            return connection;
        }

        @Override
        public void release(Connection connection) throws SQLException {
            try {
                restoredAutoCommit = connection.getAutoCommit();
            } finally {
                connection.close();
                released.incrementAndGet();
            }
        }
    }
}
