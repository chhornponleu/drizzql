package dev.drizzql.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.MappingException;
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

final class RepositoryModelTest {
    @Test
    void recordMappingOmitsGeneratedAndNullDefaultedColumnsOnInsert() {
        RepositoryModel<Task> model = RepositoryModel.create(
                RepositoryMapping.of(Task.class, Tasks.TABLE));

        RenderedQuery rendered = model.insert(
                new Task(null, "Write docs", false, null))
                .render(Dialects.SQLITE);

        assertEquals(
                "INSERT INTO \"tasks\" (\"title\", \"completed\") VALUES (?, ?)",
                rendered.sql());
        assertEquals(
                List.of(String.class, Boolean.class),
                rendered.binds().stream().map(bind -> bind.javaType()).toList());
    }

    @Test
    void entityUpdateUsesTheCompletePrimaryKeyAndDoesNotUpdateGeneratedColumns() {
        RepositoryModel<Task> model = RepositoryModel.create(
                RepositoryMapping.of(Task.class, Tasks.TABLE));
        Instant now = Instant.parse("2026-01-02T03:04:05Z");

        RenderedQuery rendered = model.update(
                new Task(7L, "Done", true, now))
                .render(Dialects.SQLITE);

        assertEquals(
                "UPDATE \"tasks\" SET \"title\" = ?, \"completed\" = ?, "
                        + "\"created_at\" = ? WHERE \"tasks\".\"id\" = ?",
                rendered.sql());
        assertEquals(
                List.of("Done", true, now, 7L),
                rendered.binds().stream().map(bind -> bind.value()).toList());
    }

    @Test
    void fullEntityUpdateDoesNotTurnAServerDefaultIntoSqlNull() {
        RepositoryModel<Task> model = RepositoryModel.create(
                RepositoryMapping.of(Task.class, Tasks.TABLE));

        assertThrows(
                IllegalArgumentException.class,
                () -> model.update(new Task(7L, "Done", true, null)));
    }

    @Test
    void compositeKeysPreserveConfiguredOrder() {
        RepositoryMapping<CompositeTask> mapping = RepositoryMapping.of(
                CompositeTask.class, CompositeTasks.TABLE);
        RepositoryModel<CompositeTask> model = RepositoryModel.create(mapping);

        RenderedQuery rendered = model.delete(
                new CompositeTask("tenant-b", 12L, "Title"))
                .render(Dialects.POSTGRESQL);

        assertEquals(
                "DELETE FROM \"composite_tasks\" WHERE (\"composite_tasks\".\"tenant_id\" = ? "
                        + "AND \"composite_tasks\".\"id\" = ?)",
                rendered.sql());
        assertEquals(List.of("tenant-b", 12L),
                rendered.binds().stream().map(bind -> bind.value()).toList());
    }

    @Test
    void javaBeansRequireAUsablePropertyShape() {
        RepositoryModel<MutableTask> model = RepositoryModel.create(
                RepositoryMapping.of(MutableTask.class, Tasks.TABLE));
        MutableTask task = new MutableTask();
        task.setId(2L);
        task.setTitle("Bean");
        task.setCompleted(false);

        RenderedQuery rendered = model.insert(task).render(Dialects.SQLITE);

        assertEquals(
                "INSERT INTO \"tasks\" (\"title\", \"completed\") VALUES (?, ?)",
                rendered.sql());
    }

    @Test
    void schemaMetadataSurvivesAliases() {
        Table alias = Tasks.TABLE.as("t");
        Column<?> id = alias.column(Tasks.ID);
        Column<?> createdAt = alias.column(Tasks.CREATED_AT);

        assertTrue(id.generated());
        assertTrue(createdAt.hasDefault());
        assertEquals(List.of(id), alias.primaryKey().columns());
        assertThrows(IllegalStateException.class,
                () -> TaskWithoutKey.TABLE.primaryKey());
    }

    @Test
    void badEntityShapesFailDuringRepositoryConstruction() {
        IllegalArgumentException missing = assertThrows(
                IllegalArgumentException.class,
                () -> RepositoryModel.create(RepositoryMapping.of(
                        MissingCompleted.class, Tasks.TABLE)));
        assertTrue(missing.getMessage().contains("completed"));

        MappingException wrongBean = assertThrows(
                MappingException.class,
                () -> RepositoryModel.create(RepositoryMapping.of(
                        NoDefaultConstructor.class, Tasks.TABLE)));
        assertTrue(wrongBean.getMessage().contains("no-argument constructor"));
    }

    @Test
    void explicitPropertyMappingAndIgnoredViewFieldsWork() {
        RepositoryModel<DisplayTask> renamed = RepositoryModel.create(
                RepositoryMapping.of(DisplayTask.class, Tasks.TABLE)
                        .column("displayName", Tasks.TITLE));
        RenderedQuery rendered = renamed.insert(
                new DisplayTask(null, "Mapped", false, null))
                .render(Dialects.SQLITE);
        assertTrue(rendered.sql().contains("\"title\""));

        RepositoryModel<TaskWithNotes> view = RepositoryModel.create(
                RepositoryMapping.of(TaskWithNotes.class, Tasks.TABLE)
                        .ignore("notes"));
        assertEquals(
                "INSERT INTO \"tasks\" (\"title\", \"completed\") VALUES (?, ?)",
                view.insert(
                        new TaskWithNotes(null, "View", false, null, List.of()))
                        .render(Dialects.SQLITE)
                        .sql());
    }

    @Test
    void mappedJavaBeanPropertiesRequireSetters() {
        assertThrows(
                IllegalArgumentException.class,
                () -> RepositoryModel.create(
                        RepositoryMapping.of(ReadOnlyTitleBean.class, Tasks.TABLE)));
    }

    record Task(Long id, String title, boolean completed, Instant createdAt) {
    }

    record MissingCompleted(Long id, String title, Instant createdAt) {
    }

    record CompositeTask(String tenantId, long id, String title) {
    }

    record DisplayTask(Long id, String displayName, boolean completed, Instant createdAt) {
    }

    record TaskWithNotes(
            Long id,
            String title,
            boolean completed,
            Instant createdAt,
            List<String> notes) {
    }

    static final class MutableTask {
        private Long id;
        private String title;
        private boolean completed;
        private Instant createdAt;

        public MutableTask() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public boolean isCompleted() {
            return completed;
        }

        public void setCompleted(boolean completed) {
            this.completed = completed;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
            this.createdAt = createdAt;
        }
    }

    static final class NoDefaultConstructor {
        NoDefaultConstructor(long id, String title, boolean completed, Instant createdAt) {
        }

        public long getId() {
            return 0;
        }

        public void setId(long id) {
        }

        public String getTitle() {
            return null;
        }

        public void setTitle(String title) {
        }

        public boolean isCompleted() {
            return false;
        }

        public void setCompleted(boolean completed) {
        }

        public Instant getCreatedAt() {
            return null;
        }

        public void setCreatedAt(Instant createdAt) {
        }
    }

    static final class ReadOnlyTitleBean {
        private final Long id = null;
        private String title = "read only";
        private final boolean completed = false;
        private final Instant createdAt = null;

        ReadOnlyTitleBean() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
        }

        public String getTitle() {
            return title;
        }

        public boolean isCompleted() {
            return completed;
        }

        public void setCompleted(boolean completed) {
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
        }
    }

    static final class Tasks extends Table {
        static final Tasks TABLE = new Tasks();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final Column<Boolean> COMPLETED = TABLE.completed;
        static final Column<Instant> CREATED_AT = TABLE.createdAt;
        static final Key PRIMARY_KEY = TABLE.key;

        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<Boolean> completed;
        private final Column<Instant> createdAt;
        private final Key key;

        private Tasks() {
            super("tasks");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            completed = booleanColumn("completed", false);
            createdAt = defaultedTimestampColumn("created_at");
            key = primaryKey(id);
        }
    }

    static final class CompositeTasks extends Table {
        static final CompositeTasks TABLE = new CompositeTasks();
        static final StringColumn TENANT_ID = TABLE.tenantId;
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final Key PRIMARY_KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Key key;

        private CompositeTasks() {
            super("composite_tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            key = primaryKey(tenantId, id);
        }
    }

    static final class TaskWithoutKey extends Table {
        static final TaskWithoutKey TABLE = new TaskWithoutKey();

        private TaskWithoutKey() {
            super("tasks_without_key");
            bigintColumn("id", false);
        }
    }
}
