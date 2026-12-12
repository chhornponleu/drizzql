package dev.drizzql.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.drizzql.jdbc.DataAccessException;
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Insert;
import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.RelationResult;
import dev.drizzql.relation.Relationship;
import dev.drizzql.repository.DrizzqlRepository;
import dev.drizzql.repository.RepositoryRelation;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.schema.Key;
import dev.drizzql.sql.Dialect;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("compatibility")
abstract class EngineCompatibilityTck {
    protected abstract DataSource dataSource();

    protected abstract Dialect dialect();

    protected abstract String createTableSql();

    @BeforeEach
    void createTable() throws Exception {
        try (Connection connection = dataSource().getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS compat_tasks");
            statement.execute(createTableSql());
        }
    }

    @Test
    void coversCrudProjectionCodecAndRollbackBehavior() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        UUID externalId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-04-05T06:07:08.123456Z");
        long id = db.insertGeneratedKey(
                Insert.into(CompatibilityTasks.TABLE)
                        .set(CompatibilityTasks.TITLE, "typed")
                        .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                        .set(CompatibilityTasks.EXTERNAL_ID, externalId)
                        .set(CompatibilityTasks.CREATED_AT, createdAt)
                        .generatedKey(CompatibilityTasks.ID),
                CompatibilityTasks.ID);

        CompatibilityTask task = db.select(
                        Select.from(CompatibilityTasks.TABLE)
                                .select(CompatibilityTasks.TITLE)
                                .select(CompatibilityTasks.ID)
                                .select(CompatibilityTasks.STATUS)
                                .select(CompatibilityTasks.EXTERNAL_ID.as("externalId"))
                                .select(CompatibilityTasks.CREATED_AT.as("createdAt")),
                        Records.mapper(CompatibilityTask.class))
                .getFirst();
        assertEquals(
                new CompatibilityTask("typed", id, CompatibilityStatus.ACTIVE, externalId, createdAt),
                task);

        assertEquals(1, db.update(Update.table(CompatibilityTasks.TABLE)
                .set(CompatibilityTasks.TITLE, "updated")
                .where(CompatibilityTasks.ID.eq(id))));
        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            tx.insert(Insert.into(CompatibilityTasks.TABLE)
                    .set(CompatibilityTasks.TITLE, "rolled-back")
                    .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                    .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                    .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH));
            throw new IllegalStateException("rollback");
        }));
        assertEquals(1L, db.select(
                Select.from(CompatibilityTasks.TABLE).select(CompatibilityTasks.ID),
                (row, rowNumber) -> row.valueAt(0)).size());
    }

    @Test
    void repositoryCoversCrudCodecsGeneratedKeysAndRollback() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        CompatibilityTaskRepository repository = new CompatibilityTaskRepository(db);
        UUID externalId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-04-05T06:07:08.123456Z");
        CompatibilityTask incoming = new CompatibilityTask(
                "repository", 0, CompatibilityStatus.ACTIVE, externalId, createdAt);

        CompatibilityTask created;
        if (dialect().capabilities().supportsReturnedRows()) {
            created = repository.insert(incoming).returning();
        } else {
            long id = repository.insert(incoming).generatedKey();
            created = repository.findByKey(id).orElseThrow();
        }
        assertEquals("repository", created.title());
        assertEquals(externalId, created.externalId());
        assertEquals(createdAt, created.createdAt());

        assertEquals(1, repository.update()
                .set(CompatibilityTasks.STATUS, CompatibilityStatus.DONE)
                .where(CompatibilityTasks.ID.eq(created.id()))
                .execute());
        assertEquals(
                CompatibilityStatus.DONE,
                repository.findByKey(created.id()).orElseThrow().status());

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            repository.using(tx).insert(new CompatibilityTask(
                    "rolled back",
                    0,
                    CompatibilityStatus.ACTIVE,
                    UUID.randomUUID(),
                    Instant.EPOCH)).execute();
            throw new IllegalStateException("rollback");
        }));
        assertEquals(List.of(created.id()),
                repository.select().list().stream().map(CompatibilityTask::id).toList());

        assertEquals(1, repository.delete()
                .where(CompatibilityTasks.ID.eq(created.id()))
                .execute());
        assertEquals(true, repository.findByKey(created.id()).isEmpty());
    }

    @Test
    void repositoryBatchesPreserveInputCounts() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        CompatibilityTaskRepository repository = new CompatibilityTaskRepository(db);

        assertBatchSuccess(repository.insertBatch(
                new CompatibilityTask(
                        "first", 0, CompatibilityStatus.ACTIVE, UUID.randomUUID(), Instant.EPOCH),
                new CompatibilityTask(
                        "second", 0, CompatibilityStatus.ACTIVE, UUID.randomUUID(), Instant.EPOCH))
                .execute());

        List<CompatibilityTask> inserted = repository.select()
                .orderBy(CompatibilityTasks.ID.asc())
                .list();
        assertEquals(List.of("first", "second"),
                inserted.stream().map(CompatibilityTask::title).toList());

        CompatibilityTask first = new CompatibilityTask(
                "first updated",
                inserted.get(0).id(),
                CompatibilityStatus.DONE,
                inserted.get(0).externalId(),
                inserted.get(0).createdAt());
        CompatibilityTask second = new CompatibilityTask(
                "second updated",
                inserted.get(1).id(),
                CompatibilityStatus.DONE,
                inserted.get(1).externalId(),
                inserted.get(1).createdAt());
        assertBatchSuccess(repository.updateBatch(first, second).execute());
    }

    @Test
    void executesInsertAndUpdateBatches() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        int[] inserted = db.insertBatch(
                Insert.into(CompatibilityTasks.TABLE)
                        .set(CompatibilityTasks.ID, 10L)
                        .set(CompatibilityTasks.TITLE, "first")
                        .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                        .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                        .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH),
                Insert.into(CompatibilityTasks.TABLE)
                        .set(CompatibilityTasks.ID, 11L)
                        .set(CompatibilityTasks.TITLE, "second")
                        .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                        .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                        .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH));
        assertBatchSuccess(inserted);

        int[] updated = db.transaction(tx -> tx.updateBatch(
                Update.table(CompatibilityTasks.TABLE)
                        .set(CompatibilityTasks.TITLE, "first updated")
                        .where(CompatibilityTasks.ID.eq(10L)),
                Update.table(CompatibilityTasks.TABLE)
                        .set(CompatibilityTasks.STATUS, CompatibilityStatus.DONE)
                        .where(CompatibilityTasks.ID.eq(11L))));
        assertBatchSuccess(updated);

        assertEquals(List.of("first updated"), db.select(
                Select.from(CompatibilityTasks.TABLE)
                        .select(CompatibilityTasks.TITLE)
                        .where(CompatibilityTasks.ID.eq(10L)),
                (row, rowNumber) -> row.get(CompatibilityTasks.TITLE)));
        assertEquals(List.of(CompatibilityStatus.DONE), db.select(
                Select.from(CompatibilityTasks.TABLE)
                        .select(CompatibilityTasks.STATUS)
                        .where(CompatibilityTasks.ID.eq(11L)),
                (row, rowNumber) -> row.get(CompatibilityTasks.STATUS)));
    }

    @Test
    void executesMultiRowInsertAndConflictUpdate() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        Insert insert = Insert.into(CompatibilityTasks.TABLE)
                .values(
                        Insert.row()
                                .set(CompatibilityTasks.ID, 20L)
                                .set(CompatibilityTasks.TITLE, "one")
                                .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                                .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                                .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH),
                        Insert.row()
                                .set(CompatibilityTasks.ID, 21L)
                                .set(CompatibilityTasks.TITLE, "two")
                                .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                                .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                                .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH));
        if (dialect().capabilities().supportsReturnedRows()) {
            assertEquals(List.of(
                    new CompatibilityCreated(20L, "one"),
                    new CompatibilityCreated(21L, "two")),
                    db.insertReturning(
                            insert.returning(
                                    CompatibilityTasks.ID,
                                    CompatibilityTasks.TITLE),
                            CompatibilityCreated.class));
        } else {
            assertEquals(2, db.insert(insert));
        }

        Insert upsert = Insert.into(CompatibilityTasks.TABLE)
                .set(CompatibilityTasks.ID, 20L)
                .set(CompatibilityTasks.TITLE, "one updated")
                .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH);
        if (dialect().id().equals("mysql")) {
            int changed = db.insert(upsert.onDuplicateKeyUpdate(
                    ConflictUpdate.any()
                            .set(
                                    CompatibilityTasks.TITLE,
                                    CompatibilityTasks.TITLE.excluded())));
            org.junit.jupiter.api.Assertions.assertTrue(changed == 1 || changed == 2);
        } else {
            assertEquals(List.of(new CompatibilityCreated(20L, "one updated")),
                    db.insertReturning(
                            upsert.onConflictDoUpdate(
                                            ConflictUpdate.target(CompatibilityTasks.ID)
                                                    .set(
                                                            CompatibilityTasks.TITLE,
                                                            CompatibilityTasks.TITLE.excluded()))
                                    .returning(
                                            CompatibilityTasks.ID,
                                            CompatibilityTasks.TITLE),
                            CompatibilityCreated.class));
        }
    }

    private static void assertBatchSuccess(int[] counts) {
        assertEquals(2, counts.length);
        for (int count : counts) {
            org.junit.jupiter.api.Assertions.assertTrue(
                    count == 1 || count == Statement.SUCCESS_NO_INFO);
        }
    }

    @Test
    void releasesResourcesAfterMapperAndSqlFailures() {
        Drizzql db = new Drizzql(dataSource(), dialect());
        assertThrows(DataAccessException.class,
                () -> db.select(Select.from(MissingCompatibilityTable.TABLE)
                                .select(MissingCompatibilityTable.ID),
                        (row, rowNumber) -> row.valueAt(0)));

        db.insert(Insert.into(CompatibilityTasks.TABLE)
                .set(CompatibilityTasks.TITLE, "visible")
                .set(CompatibilityTasks.STATUS, CompatibilityStatus.ACTIVE)
                .set(CompatibilityTasks.EXTERNAL_ID, UUID.randomUUID())
                .set(CompatibilityTasks.CREATED_AT, Instant.EPOCH));
        assertThrows(DataAccessException.class,
                () -> db.select(
                        Select.from(CompatibilityTasks.TABLE).select(CompatibilityTasks.TITLE),
                        (row, rowNumber) -> {
                            throw new DataAccessException("mapper failed");
                        }));
        assertEquals(List.of("visible"), db.select(
                Select.from(CompatibilityTasks.TABLE).select(CompatibilityTasks.TITLE),
                (row, rowNumber) -> row.get(CompatibilityTasks.TITLE)));
    }

    @Test
    void executesOneBatchedRelationSelectForAllRoots() throws Exception {
        try (Connection connection = dataSource().getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS compat_relation_tasks");
            statement.execute("DROP TABLE IF EXISTS compat_projects");
            statement.execute("""
                    CREATE TABLE compat_projects (
                      tenant_id VARCHAR(32) NOT NULL,
                      id BIGINT NOT NULL,
                      name VARCHAR(255) NOT NULL,
                      PRIMARY KEY (tenant_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE compat_relation_tasks (
                      tenant_id VARCHAR(32) NOT NULL,
                      id BIGINT NOT NULL,
                      project_id BIGINT NOT NULL,
                      title VARCHAR(255) NOT NULL,
                      PRIMARY KEY (tenant_id, id)
                    )
                    """);
            statement.execute("INSERT INTO compat_projects VALUES ('same', 1, 'one'), ('same', 2, 'two')");
            statement.execute("""
                    INSERT INTO compat_relation_tasks VALUES
                      ('same', 10, 1, 'one-child'),
                      ('same', 20, 2, 'two-child')
                    """);
        }
        StatementCountingDataSource counter = new StatementCountingDataSource(dataSource());
        Drizzql countedDb = new Drizzql(counter, dialect());
        counter.reset();

        CompatibilityProjectRepository projects =
                new CompatibilityProjectRepository(countedDb);
        RelationResult<CompatibilityProject> graph = projects.select()
                .orderBy(CompatibilityProjects.ID.asc())
                .with(CompatibilityRelations.TASKS)
                .fetch();

        assertEquals(2, counter.executions());
        assertEquals(List.of("one-child"),
                graph.related(CompatibilityRelations.TASKS, graph.roots().get(0)).stream()
                .map(CompatibilityTaskRelation::title).toList());
        assertEquals(List.of("two-child"),
                graph.related(CompatibilityRelations.TASKS, graph.roots().get(1)).stream()
                .map(CompatibilityTaskRelation::title).toList());
    }

    enum CompatibilityStatus {
        ACTIVE,
        DONE
    }

    record CompatibilityTask(
            String title,
            long id,
            CompatibilityStatus status,
            UUID externalId,
            Instant createdAt) {
    }

    record CompatibilityCreated(long id, String title) {
    }

    record CompatibilityProject(String tenantId, long id, String name) {
    }

    record CompatibilityTaskRelation(String tenantId, long id, long projectId, String title) {
    }

    static final class CompatibilityTasks extends Table {
        static final CompatibilityTasks TABLE = new CompatibilityTasks();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final Column<CompatibilityStatus> STATUS = TABLE.status;
        static final Column<UUID> EXTERNAL_ID = TABLE.externalId;
        static final Column<Instant> CREATED_AT = TABLE.createdAt;
        static final Key PRIMARY_KEY = TABLE.key;
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<CompatibilityStatus> status;
        private final Column<UUID> externalId;
        private final Column<Instant> createdAt;
        private final Key key;

        CompatibilityTasks() {
            super("compat_tasks");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            status = enumColumn("status", CompatibilityStatus.class, false);
            externalId = uuidColumn("external_id", false);
            createdAt = timestampColumn("created_at", false);
            key = primaryKey(id);
        }
    }

    static final class CompatibilityTaskRepository
            extends DrizzqlRepository<CompatibilityTask> {
        CompatibilityTaskRepository(Drizzql db) {
            super(db, CompatibilityTasks.TABLE);
        }
    }

    static final class MissingCompatibilityTable extends Table {
        static final MissingCompatibilityTable TABLE = new MissingCompatibilityTable();
        static final ComparableColumn<Long> ID = TABLE.id;
        private final ComparableColumn<Long> id;

        MissingCompatibilityTable() {
            super("missing_compat_table");
            id = bigintColumn("id", false);
        }
    }

    static final class CompatibilityProjects extends Table {
        static final CompatibilityProjects TABLE = new CompatibilityProjects();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn NAME = TABLE.name;
        static final Key KEY = TABLE.key;
        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;
        private final Key key;

        CompatibilityProjects() {
            super("compat_projects");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
            key = primaryKey(tenantId, id);
        }
    }

    static final class CompatibilityRelationTasks extends Table {
        static final CompatibilityRelationTasks TABLE = new CompatibilityRelationTasks();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        static final StringColumn TITLE = TABLE.title;
        static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        static final Key KEY = TABLE.key;
        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final StringColumn title;
        private final Key key;

        CompatibilityRelationTasks() {
            super("compat_relation_tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            projectId = bigintColumn("project_id", false);
            title = varcharColumn("title", false);
            key = primaryKey(tenantId, id);
        }
    }

    static final class CompatibilityProjectRepository
            extends DrizzqlRepository<CompatibilityProject> {
        CompatibilityProjectRepository(Drizzql db) {
            super(db, CompatibilityProjects.TABLE);
        }
    }

    static final class CompatibilityRelations {
        static final RepositoryRelation<
                CompatibilityProject,
                CompatibilityTaskRelation> TASKS =
                RepositoryRelation.of(
                                CompatibilityProject.class,
                                Relationship.oneToMany(
                                        CompatibilityProjects.KEY,
                                        CompatibilityRelationTasks.PROJECT_KEY),
                                CompatibilityTaskRelation.class)
                        .select(
                                CompatibilityRelationTasks.TENANT_ID,
                                CompatibilityRelationTasks.ID,
                                CompatibilityRelationTasks.PROJECT_ID,
                                CompatibilityRelationTasks.TITLE)
                        .orderBy(CompatibilityRelationTasks.ID.asc());

        private CompatibilityRelations() {
        }
    }
}
