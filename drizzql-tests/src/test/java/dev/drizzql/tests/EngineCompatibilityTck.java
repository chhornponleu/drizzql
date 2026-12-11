package dev.drizzql.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.drizzql.jdbc.DataAccessException;
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Records;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.RelationLoader;
import dev.drizzql.relation.RelationOptions;
import dev.drizzql.relation.Relationship;
import dev.drizzql.relation.RowKey;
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

        List<CompatibilityProject> roots = countedDb.select(
                Select.from(CompatibilityProjects.TABLE)
                        .select(CompatibilityProjects.TENANT_ID.as("tenantId"))
                        .select(CompatibilityProjects.ID, CompatibilityProjects.NAME)
                        .orderBy(CompatibilityProjects.ID.asc()),
                Records.mapper(CompatibilityProject.class));
        var tasks = new RelationLoader(countedDb).load(
                Relationship.oneToMany(
                        CompatibilityProjects.KEY,
                        CompatibilityRelationTasks.PROJECT_KEY),
                roots,
                project -> RowKey.of(project.tenantId(), project.id()),
                Select.from(CompatibilityRelationTasks.TABLE)
                        .select(CompatibilityRelationTasks.TENANT_ID.as("tenantId"))
                        .select(CompatibilityRelationTasks.ID)
                        .select(CompatibilityRelationTasks.PROJECT_ID.as("projectId"))
                        .select(CompatibilityRelationTasks.TITLE)
                        .orderBy(CompatibilityRelationTasks.ID.asc()),
                Records.mapper(CompatibilityTaskRelation.class),
                RelationOptions.defaults());

        assertEquals(2, counter.executions());
        assertEquals(List.of("one-child"), tasks.children(roots.get(0)).stream()
                .map(CompatibilityTaskRelation::title).toList());
        assertEquals(List.of("two-child"), tasks.children(roots.get(1)).stream()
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
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<CompatibilityStatus> status;
        private final Column<UUID> externalId;
        private final Column<Instant> createdAt;

        CompatibilityTasks() {
            super("compat_tasks");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            status = enumColumn("status", CompatibilityStatus.class, false);
            externalId = uuidColumn("external_id", false);
            createdAt = timestampColumn("created_at", false);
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
        static final Key KEY = Key.of(TENANT_ID, ID);
        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;

        CompatibilityProjects() {
            super("compat_projects");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
        }
    }

    static final class CompatibilityRelationTasks extends Table {
        static final CompatibilityRelationTasks TABLE = new CompatibilityRelationTasks();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        static final StringColumn TITLE = TABLE.title;
        static final Key PROJECT_KEY = Key.of(TENANT_ID, PROJECT_ID);
        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final StringColumn title;

        CompatibilityRelationTasks() {
            super("compat_relation_tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            projectId = bigintColumn("project_id", false);
            title = varcharColumn("title", false);
        }
    }
}
