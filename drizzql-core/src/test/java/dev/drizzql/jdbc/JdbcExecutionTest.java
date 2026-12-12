package dev.drizzql.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.query.Insert;
import dev.drizzql.query.Bind;
import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.query.Delete;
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
import java.util.ArrayList;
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
                TaskRead.class);

        assertEquals(List.of(new TaskRead("typed", id, TaskStatus.ACTIVE, externalId, createdAt)), rows);
        assertEquals(1, db.update(Update.table(TaskRows.TABLE)
                .set(TaskRows.TITLE, "updated")
                .where(TaskRows.ID.eq(id))));
        assertEquals("updated", db.select(
                        Select.from(TaskRows.TABLE).select(TaskRows.TITLE).where(TaskRows.ID.eq(id)),
                        (row, rowNumber) -> row.get(TaskRows.TITLE))
                .getFirst());
        assertEquals("updated", db.select(
                        Select.from(TaskRows.TABLE)
                                .select(TaskRows.TITLE)
                                .where(TaskRows.ID.eq(id)),
                        (row, rowNumber) -> row.get(TaskRows.TITLE))
                .getFirst());
    }

    @Test
    void executesInsertAndUpdateBatchesInInputOrder() {
        int[] inserted = db.insertBatch(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.ID, 10L)
                        .set(TaskRows.TITLE, "first")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH),
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.ID, 11L)
                        .set(TaskRows.TITLE, "second")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH));
        assertArrayEquals(new int[]{1, 1}, inserted);

        int[] updated = db.transaction(tx -> tx.updateBatch(
                Update.table(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "first updated")
                        .where(TaskRows.ID.eq(10L)),
                Update.table(TaskRows.TABLE)
                        .set(TaskRows.STATUS, TaskStatus.DONE)
                        .where(TaskRows.ID.eq(11L))));
        assertArrayEquals(new int[]{1, 1}, updated);

        assertEquals(List.of("first updated"), db.select(
                Select.from(TaskRows.TABLE)
                        .select(TaskRows.TITLE)
                        .where(TaskRows.ID.eq(10L)),
                (row, rowNumber) -> row.get(TaskRows.TITLE)));
        assertEquals(List.of(TaskStatus.DONE), db.select(
                Select.from(TaskRows.TABLE)
                        .select(TaskRows.STATUS)
                        .where(TaskRows.ID.eq(11L)),
                (row, rowNumber) -> row.get(TaskRows.STATUS)));
    }

    @Test
    void executesUpdateAndDeleteReturning() {
        long id = db.insertGeneratedKey(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "returning")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH)
                        .generatedKey(TaskRows.ID),
                TaskRows.ID);

        List<CreatedRow> updated = db.updateReturning(
                Update.table(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "updated")
                        .where(TaskRows.ID.eq(id))
                        .returning(TaskRows.ID, TaskRows.TITLE),
                CreatedRow.class);
        List<CreatedRow> deleted = db.transaction(tx -> tx.deleteReturning(
                Delete.from(TaskRows.TABLE)
                        .where(TaskRows.ID.eq(id))
                        .returning(TaskRows.ID, TaskRows.TITLE),
                CreatedRow.class));

        assertEquals(List.of(new CreatedRow(id, "updated")), updated);
        assertEquals(updated, deleted);
    }

    @Test
    void rejectsUnsupportedBatchInsertFeaturesBeforeWriting() {
        assertThrows(IllegalArgumentException.class, () -> db.insertBatch(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "not inserted")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH)
                        .returning(TaskRows.ID)));
        assertEquals(0L, db.select(
                        Select.from(TaskRows.TABLE).select(TaskRows.ID),
                        (row, rowNumber) -> row.get(TaskRows.ID))
                .size());
    }

    @Test
    void insertsMultipleRowsAndUpsertsWithReturning() {
        List<CreatedRow> created = db.transaction(tx -> tx.insertReturning(
                Insert.into(TaskRows.TABLE)
                        .values(
                        Insert.row()
                                .set(TaskRows.ID, 20L)
                                .set(TaskRows.TITLE, "one")
                                .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                                .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                                .set(TaskRows.CREATED_AT, Instant.EPOCH),
                        Insert.row()
                                .set(TaskRows.ID, 21L)
                                .set(TaskRows.TITLE, "two")
                                .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                                .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                                .set(TaskRows.CREATED_AT, Instant.EPOCH))
                        .returning(TaskRows.ID, TaskRows.TITLE),
                CreatedRow.class));
        assertEquals(List.of(
                new CreatedRow(20L, "one"),
                new CreatedRow(21L, "two")), created);

        List<CreatedRow> upserted = db.insertReturning(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.ID, 20L)
                        .set(TaskRows.TITLE, "one updated")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH)
                        .onConflictDoUpdate(ConflictUpdate.target(TaskRows.ID)
                                .set(TaskRows.TITLE, TaskRows.TITLE.excluded()))
                        .returning(TaskRows.ID, TaskRows.TITLE),
                CreatedRow.class);
        assertEquals(List.of(new CreatedRow(20L, "one updated")), upserted);

        List<CreatedRow> ignored = db.insertReturning(
                Insert.into(TaskRows.TABLE)
                        .set(TaskRows.ID, 20L)
                        .set(TaskRows.TITLE, "ignored")
                        .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                        .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                        .set(TaskRows.CREATED_AT, Instant.EPOCH)
                        .onConflictDoNothing(TaskRows.ID)
                        .returning(TaskRows.ID, TaskRows.TITLE),
                CreatedRow.class);
        assertEquals(List.of(), ignored);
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

    @Test
    void logsRenderedQueriesAndOrderedTypedBindsAcrossTransactions() {
        List<LoggedQuery> queries = new ArrayList<>();
        List<QueryMetrics> metrics = new ArrayList<>();
        Drizzql logged = new Drizzql(connections, Dialects.SQLITE, CodecRegistry.defaults(),
                new QueryLogger() {
                    public void log(String sql, List<Bind<?>> binds) {
                        queries.add(new LoggedQuery(sql, List.copyOf(binds)));
                    }

                    public void completed(QueryMetrics result) {
                        metrics.add(result);
                    }
                });
        logged.insert(Insert.into(TaskRows.TABLE)
                .set(TaskRows.TITLE, "private value")
                .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                .set(TaskRows.CREATED_AT, Instant.EPOCH)
                .set(TaskRows.OPTIONAL_NUMBER, (Integer) null));
        long id = logged.transaction(tx -> {
            long inserted = tx.insertReturning(
                    Insert.into(TaskRows.TABLE)
                            .set(TaskRows.TITLE, "returned")
                            .set(TaskRows.STATUS, TaskStatus.ACTIVE)
                            .set(TaskRows.EXTERNAL_ID, UUID.randomUUID())
                            .set(TaskRows.CREATED_AT, Instant.EPOCH)
                            .returning(TaskRows.ID),
                    TaskRows.ID);
            tx.transaction(nested -> {
                nested.insertGeneratedKey(insert("nested"), TaskRows.ID);
                nested.update(Update.table(TaskRows.TABLE)
                        .set(TaskRows.TITLE, "updated")
                        .where(TaskRows.ID.eq(inserted)));
                return null;
            });
            return inserted;
        });
        logged.select(Select.from(TaskRows.TABLE).select(TaskRows.TITLE).where(TaskRows.ID.eq(id)),
                (row, rowNumber) -> row.get(TaskRows.TITLE));
        logged.delete(Delete.from(TaskRows.TABLE).where(TaskRows.ID.eq(id)));
        assertThrows(DataAccessException.class, () -> logged.select(
                Select.from(MissingTable.TABLE).select(MissingTable.ID), (row, rowNumber) -> row.valueAt(0)));

        assertEquals(7, queries.size());
        assertTrue(queries.get(0).sql().startsWith("INSERT"));
        assertFalse(queries.get(0).sql().contains("private value"));
        assertEquals("private value", queries.get(0).binds().getFirst().value());
        Bind<?> nullBind = queries.get(0).binds().getLast();
        assertEquals(null, nullBind.value());
        assertEquals(Integer.class, nullBind.javaType());
        assertEquals(TaskRows.OPTIONAL_NUMBER.sqlType(), nullBind.sqlType());
        assertTrue(queries.get(1).sql().contains("RETURNING"));
        assertTrue(queries.get(2).sql().startsWith("INSERT"));
        assertTrue(queries.get(3).sql().startsWith("UPDATE"));
        assertTrue(queries.get(4).sql().startsWith("SELECT"));
        assertEquals(id, queries.get(4).binds().getFirst().value());
        assertTrue(queries.get(5).sql().startsWith("DELETE"));
        assertTrue(queries.get(6).sql().contains("missing_table"));
        assertEquals(queries.stream().map(LoggedQuery::sql).toList(),
                metrics.stream().map(QueryMetrics::sql).toList());
        assertTrue(metrics.subList(0, 6).stream().allMatch(QueryMetrics::success));
        assertFalse(metrics.getLast().success());
        assertTrue(metrics.stream().allMatch(result -> result.elapsedNanos() >= 0));
        assertEquals(queries.getFirst().binds(), metrics.getFirst().binds());
        assertEquals(connections.acquired.get(), connections.released.get());
    }

    @Test
    void metricsIncludeRowMappingAndReportMappingFailure() {
        insert(db, "one");
        List<QueryMetrics> metrics = new ArrayList<>();
        Drizzql logged = new Drizzql(connections, Dialects.SQLITE, CodecRegistry.defaults(),
                QueryLogger.onCompletion(metrics::add));
        assertThrows(MappingException.class, () -> logged.select(
                Select.from(TaskRows.TABLE).select(TaskRows.ID),
                (row, number) -> {
                    try {
                        Thread.sleep(30);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new SQLException("Interrupted while mapping", exception);
                    }
                    throw new MappingException("mapper failed");
                }));
        assertEquals(1, metrics.size());
        assertFalse(metrics.getFirst().success());
        assertTrue(metrics.getFirst().elapsedNanos() >= 20_000_000L);
    }

    @Test
    void completionLoggerErrorsPreserveDatabaseFailuresAndMayFollowAWrite() {
        IllegalStateException loggerFailure = new IllegalStateException("completion logger failed");
        Drizzql logged = new Drizzql(connections, Dialects.SQLITE, CodecRegistry.defaults(),
                QueryLogger.onCompletion(metrics -> { throw loggerFailure; }));
        assertEquals(loggerFailure, assertThrows(IllegalStateException.class, () -> insert(logged, "persisted")));
        assertEquals(List.of("persisted"), titles(db));

        DataAccessException failure = assertThrows(DataAccessException.class, () -> logged.select(
                Select.from(MissingTable.TABLE).select(MissingTable.ID), (row, number) -> row.valueAt(0)));
        assertEquals(List.of(loggerFailure), List.of(failure.getSuppressed()));
        assertEquals(connections.acquired.get(), connections.released.get());
    }

    @Test
    void loggerFailurePreventsStatementAndRollsBackTransaction() {
        List<QueryMetrics> metrics = new ArrayList<>();
        Drizzql logged = new Drizzql(connections, Dialects.SQLITE, CodecRegistry.defaults(), new QueryLogger() {
            public void log(String sql, List<Bind<?>> binds) {
                if (binds.stream().anyMatch(bind -> "blocked".equals(bind.value()))) {
                    throw new IllegalStateException("logger failed");
                }
            }

            public void completed(QueryMetrics result) {
                metrics.add(result);
            }
        });

        assertThrows(IllegalStateException.class, () -> logged.transaction(tx -> {
            insert(tx, "before");
            insert(tx, "blocked");
            return null;
        }));
        assertEquals(List.of(), titles(db));
        assertEquals(1, metrics.size());
        assertTrue(metrics.getFirst().success());
        assertEquals(connections.acquired.get(), connections.released.get());
    }

    @Test
    void completionLoggerFailureRollsBackTransaction() {
        Drizzql logged = new Drizzql(connections, Dialects.SQLITE, CodecRegistry.defaults(),
                QueryLogger.onCompletion(metrics -> { throw new IllegalStateException("logger failed"); }));

        assertThrows(IllegalStateException.class, () -> logged.transaction(tx -> {
            insert(tx, "rolled back");
            return null;
        }));
        assertEquals(List.of(), titles(db));
        assertEquals(connections.acquired.get(), connections.released.get());
    }

    private record LoggedQuery(String sql, List<Bind<?>> binds) {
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

    public record CreatedRow(long id, String title) {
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
