package dev.drizzql.repository;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.query.ConflictUpdate;
import dev.drizzql.relation.RelationResult;
import dev.drizzql.relation.Relationship;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import dev.drizzql.sql.UnsupportedDialectFeatureException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class DrizzqlRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    private Drizzql db;
    private SQLiteDataSource dataSource;
    private TodoRepository todos;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("repository.sqlite"));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE todos (
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      title TEXT NOT NULL,
                      completed INTEGER NOT NULL,
                      created_at INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE todo_notes (
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      todo_id INTEGER NOT NULL REFERENCES todos(id),
                      body TEXT NOT NULL
                    )
                    """);
        }
        db = new Drizzql(dataSource, Dialects.SQLITE);
        todos = new TodoRepository(db);
    }

    @Test
    void insertsSelectsUpdatesAndDeletesEntities() {
        Todo created = todos.insert(
                        new Todo(null, "Repository", false, null))
                .returning();

        assertTrue(created.id() > 0);
        assertEquals(Instant.EPOCH, created.createdAt());
        assertEquals(created, todos.findByKey(created.id()).orElseThrow());
        assertEquals(List.of(created), todos.select().where(Todos.ID.eq(created.id())).list());
        assertEquals(created, todos.select().where(Todos.ID.eq(created.id())).first().orElseThrow());

        Todo saved = todos.update(new Todo(
                        created.id(), "Revised", true, created.createdAt()))
                .returning();
        assertEquals("Revised", saved.title());
        assertTrue(saved.completed());

        List<Todo> returned = todos.update()
                .set(Todos.TITLE, "Completed")
                .where(Todos.COMPLETED.eq(true))
                .returning();
        assertEquals(List.of(new Todo(
                created.id(), "Completed", true, created.createdAt())), returned);

        List<TodoSummary> summaries = todos.select()
                .select(Todos.ID, Todos.TITLE)
                .list(TodoSummary.class);
        assertEquals(List.of(new TodoSummary(created.id(), "Completed")), summaries);

        assertEquals(saved.id(), todos.delete(returned.getFirst()).returning().id());
        assertTrue(todos.findByKey(created.id()).isEmpty());
    }

    @Test
    void supportsGeneratedKeysAndConflictUpdates() {
        long id = todos.insert(new Todo(null, "Key", false, null)).generatedKey();
        assertTrue(id > 0);

        Todo incoming = new Todo(id, "Upserted", true, null);
        Todo saved = todos.insert(incoming)
                .includeGenerated(Todos.ID)
                .onConflictDoUpdate(
                        ConflictUpdate.target(Todos.ID)
                                .set(Todos.TITLE, Todos.TITLE.excluded())
                                .set(Todos.COMPLETED, Todos.COMPLETED.excluded()))
                .returning();

        assertEquals(new Todo(id, "Upserted", true, Instant.EPOCH), saved);
    }

    @Test
    void insertsMultipleRowsAndExecutesOrderedBatches() {
        List<Todo> created = todos.insertAll(List.of(
                        new Todo(null, "One", false, null),
                        new Todo(null, "Two", false, null)))
                .returning();
        assertEquals(List.of("One", "Two"), created.stream().map(Todo::title).toList());

        assertArrayEquals(new int[]{1, 1}, todos.insertBatch(
                        new Todo(null, "Three", false, null),
                        new Todo(null, "Four", false, Instant.EPOCH))
                .execute());

        Todo one = todos.select().where(Todos.TITLE.eq("One")).first().orElseThrow();
        Todo two = todos.select().where(Todos.TITLE.eq("Two")).first().orElseThrow();
        assertArrayEquals(new int[]{1, 1}, todos.updateBatch(
                        new Todo(one.id(), "One updated", one.completed(), one.createdAt()),
                        new Todo(two.id(), "Two updated", two.completed(), two.createdAt()))
                .execute());
    }

    @Test
    void scopedRepositoryUsesTheCallerTransaction() {
        IllegalStateException expected = assertThrows(
                IllegalStateException.class,
                () -> db.transaction(tx -> {
                    todos.using(tx)
                            .insert(new Todo(null, "Rolled back", false, null))
                            .execute();
                    throw new IllegalStateException("rollback");
                }));
        assertEquals("rollback", expected.getMessage());
        assertTrue(todos.select().list().isEmpty());

        Todo committed = db.transaction(tx ->
                todos.using(tx)
                        .insert(new Todo(null, "Committed", false, null))
                        .returning());
        assertEquals("Committed", committed.title());
    }

    @Test
    void criteriaMutationsRequireWhereAndJavaBeansMapBack() {
        assertThrows(IllegalStateException.class, () ->
                todos.delete().execute());
        assertThrows(IllegalStateException.class, () ->
                todos.update().set(Todos.TITLE, "No").execute());

        MutableTodoRepository mutable = new MutableTodoRepository(db);
        MutableTodo inserted = mutable.insert(new MutableTodo("Bean")).returning();
        assertTrue(inserted.getId() > 0);
        assertEquals(inserted.getId(), mutable.findByKey(inserted.getId())
                .orElseThrow().getId());
    }

    @Test
    void repositoryRelationsUseTypedBatchedAssembly() {
        Todo one = todos.insert(new Todo(null, "One", false, null)).returning();
        Todo two = todos.insert(new Todo(null, "Two", false, null)).returning();
        TodoNoteRepository notes = new TodoNoteRepository(db);
        notes.insert(new TodoNote(null, one.id(), "First")).returning();
        notes.insert(new TodoNote(null, one.id(), "Second")).returning();

        RelationResult<Todo> graph = todos.select()
                .orderBy(Todos.ID.asc())
                .with(TodoRelations.NOTES)
                .fetch();

        assertEquals(List.of(one, two), graph.roots());
        assertEquals(
                List.of("First", "Second"),
                graph.related(TodoRelations.NOTES, one).stream().map(TodoNote::body).toList());
        assertEquals(List.of(), graph.related(TodoRelations.NOTES, two));
    }

    @Test
    void unsupportedReturningFailsBeforeJdbcMutation() {
        Todo created = todos.insert(new Todo(null, "Protected", false, null)).returning();
        TodoRepository mysql = new TodoRepository(
                new Drizzql(dataSource, Dialects.MYSQL_84));

        assertThrows(
                UnsupportedDialectFeatureException.class,
                () -> mysql.insert(new Todo(null, "Not inserted", false, null)).returning());
        assertThrows(
                UnsupportedDialectFeatureException.class,
                () -> mysql.update()
                        .set(Todos.TITLE, "Not updated")
                        .where(Todos.ID.eq(created.id()))
                        .returning());
        assertThrows(
                UnsupportedDialectFeatureException.class,
                () -> mysql.delete()
                        .where(Todos.ID.eq(created.id()))
                        .returning());

        assertEquals("Protected", todos.findByKey(created.id()).orElseThrow().title());
        assertEquals(1, todos.select().list().size());
    }

    record Todo(Long id, String title, boolean completed, Instant createdAt) {
    }

    record TodoSummary(long id, String title) {
    }

    record TodoNote(Long id, long todoId, String body) {
    }

    static final class MutableTodo {
        private Long id;
        private String title;
        private boolean completed;
        private Instant createdAt;

        MutableTodo() {
        }

        MutableTodo(String title) {
            this.title = title;
            this.completed = false;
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

    static final class TodoRepository extends DrizzqlRepository<Todo> {
        TodoRepository(Drizzql db) {
            super(db, Todos.TABLE);
        }
    }

    static final class MutableTodoRepository extends DrizzqlRepository<MutableTodo> {
        MutableTodoRepository(Drizzql db) {
            super(db, Todos.TABLE);
        }
    }

    static final class TodoNoteRepository extends DrizzqlRepository<TodoNote> {
        TodoNoteRepository(Drizzql db) {
            super(db, TodoNotes.TABLE);
        }
    }

    static final class TodoRelations {
        static final RepositoryRelation<Todo, TodoNote> NOTES =
                RepositoryRelation.of(Todo.class, TodoNotes.TODOS, TodoNote.class)
                        .select(
                                TodoNotes.ID,
                                TodoNotes.TODO_ID,
                                TodoNotes.BODY)
                        .orderBy(TodoNotes.ID.asc());

        private TodoRelations() {
        }
    }

    static final class Todos extends Table {
        static final Todos TABLE = new Todos();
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

        private Todos() {
            super("todos");
            id = generatedBigintColumn("id");
            title = varcharColumn("title", false);
            completed = booleanColumn("completed", false);
            createdAt = defaultedTimestampColumn("created_at");
            key = primaryKey(id);
        }
    }

    static final class TodoNotes extends Table {
        static final TodoNotes TABLE = new TodoNotes();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final ComparableColumn<Long> TODO_ID = TABLE.todoId;
        static final StringColumn BODY = TABLE.body;
        static final Key PRIMARY_KEY = TABLE.key;
        static final Key TODO_KEY = Key.of(TODO_ID);
        static final Relationship TODOS = Relationship.oneToMany(
                Todos.PRIMARY_KEY, TODO_KEY);

        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> todoId;
        private final StringColumn body;
        private final Key key;

        private TodoNotes() {
            super("todo_notes");
            id = generatedBigintColumn("id");
            todoId = bigintColumn("todo_id", false);
            body = varcharColumn("body", false);
            key = primaryKey(id);
        }
    }
}
