package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.sqlite.SQLiteDataSource;

final class TodoServiceRelationTest {
    @TempDir
    Path directory;

    @Test
    void todoReadsBatchNotesForOneAndFiftyParents() throws Exception {
        SQLiteDataSource raw = new SQLiteDataSource();
        raw.setUrl("jdbc:sqlite:" + directory.resolve("todos.sqlite"));
        raw.setEnforceForeignKeys(true);
        Flyway.configure().dataSource(raw).locations("classpath:db/migration/sqlite").load().migrate();
        AtomicInteger selects = new AtomicInteger();
        List<String> sql = new ArrayList<>();
        Drizzql db = new Drizzql(
                counting(raw, selects), Dialects.SQLITE, (statement, binds) -> sql.add(statement));
        TodoService service = todoService(db);

        assertEquals(0, service.list().size());
        assertEquals(1, selects.getAndSet(0));
        try (Connection connection = raw.getConnection();
                PreparedStatement todo = connection.prepareStatement(
                        "INSERT INTO todos (id, title, completed) VALUES (?, ?, 0)");
                PreparedStatement note = connection.prepareStatement(
                        "INSERT INTO todo_notes (todo_id, body) VALUES (?, ?)")) {
            for (int id = 1; id <= 50; id++) {
                todo.setInt(1, id);
                todo.setString(2, "todo-" + id);
                todo.executeUpdate();
                if (id < 50) {
                    note.setInt(1, id);
                    note.setString(2, "note-" + id);
                    note.executeUpdate();
                }
            }
        }

        Todo one = service.get(1).orElseThrow();
        assertEquals("note-1", one.notes().getFirst().body());
        assertEquals(2, selects.getAndSet(0));
        sql.clear();

        var all = service.list();
        assertEquals(50, all.size());
        for (int index = 0; index < 49; index++) {
            assertEquals("note-" + (index + 1), all.get(index).notes().getFirst().body());
        }
        assertEquals(java.util.List.of(), all.getLast().notes());
        assertEquals(2, selects.getAndSet(0));
        assertEquals(2, sql.size());
        assertTrueSingleColumnIn(sql.getLast(), 50);
        assertEquals(true, service.get(999).isEmpty());
        assertEquals(1, selects.get());
    }

    @Test
    void largeTodoPageUsesInAndSplitsAtTheBindLimit() throws Exception {
        SQLiteDataSource raw = new SQLiteDataSource();
        raw.setUrl("jdbc:sqlite:" + directory.resolve("large.sqlite"));
        raw.setEnforceForeignKeys(true);
        Flyway.configure().dataSource(raw).locations("classpath:db/migration/sqlite").load().migrate();
        try (Connection connection = raw.getConnection();
                PreparedStatement todo = connection.prepareStatement(
                        "INSERT INTO todos (id, title, completed) VALUES (?, ?, 0)");
                PreparedStatement note = connection.prepareStatement(
                        "INSERT INTO todo_notes (todo_id, body) VALUES (?, ?)")) {
            connection.setAutoCommit(false);
            for (int id = 1; id <= 1000; id++) {
                todo.setInt(1, id);
                todo.setString(2, "todo-" + id);
                todo.addBatch();
            }
            todo.executeBatch();
            for (int id : new int[]{1, 1000}) {
                note.setInt(1, id);
                note.setString(2, "note-" + id);
                note.addBatch();
            }
            note.executeBatch();
            connection.commit();
        }
        AtomicInteger selects = new AtomicInteger();
        List<String> sql = new ArrayList<>();
        Drizzql db = new Drizzql(
                counting(raw, selects), Dialects.SQLITE, (statement, binds) -> sql.add(statement));
        TodoService service = todoService(db);

        List<Todo> todos = service.list();
        assertEquals(1000, todos.size());
        assertEquals("note-1", todos.getFirst().notes().getFirst().body());
        assertEquals("note-1000", todos.getLast().notes().getFirst().body());
        assertEquals(3, selects.get());
        assertTrueSingleColumnIn(sql.get(1), 999);
        assertTrueSingleColumnIn(sql.get(2), 1);
    }

    private static void assertTrueSingleColumnIn(String sql, int count) {
        org.junit.jupiter.api.Assertions.assertTrue(
                sql.contains("\"todo_notes\".\"todo_id\" IN ("), sql);
        org.junit.jupiter.api.Assertions.assertFalse(sql.contains(" OR "), sql);
        assertEquals(count, sql.chars().filter(character -> character == '?').count());
    }

    @Test
    void migrationPreservesExistingTodos() throws Exception {
        SQLiteDataSource raw = new SQLiteDataSource();
        raw.setUrl("jdbc:sqlite:" + directory.resolve("upgrade.sqlite"));
        raw.setEnforceForeignKeys(true);
        Flyway.configure().dataSource(raw).locations("classpath:db/migration/sqlite")
                .target(MigrationVersion.fromVersion("3")).load().migrate();
        try (Connection connection = raw.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO todos (id, title, completed) VALUES (1, 'existing', 0)")) {
            statement.executeUpdate();
        }
        Flyway.configure().dataSource(raw).locations("classpath:db/migration/sqlite").load().migrate();

        TodoService service = todoService(new Drizzql(raw, Dialects.SQLITE));
        Todo todo = service.get(1).orElseThrow();
        assertEquals("existing", todo.title());
        assertEquals(java.util.List.of(), todo.notes());
    }

    private static DataSource counting(DataSource delegate, AtomicInteger selects) {
        return new DelegatingDataSource(delegate) {
            @Override
            public Connection getConnection() throws java.sql.SQLException {
                Connection connection = super.getConnection();
                return (Connection) Proxy.newProxyInstance(
                        Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                        (proxy, method, args) -> {
                            try {
                                Object value = method.invoke(connection, args);
                                if (value instanceof PreparedStatement statement
                                        && method.getName().equals("prepareStatement")
                                        && ((String) args[0]).stripLeading().regionMatches(true, 0, "select", 0, 6)) {
                                    return Proxy.newProxyInstance(
                                            PreparedStatement.class.getClassLoader(),
                                            new Class<?>[]{PreparedStatement.class},
                                            (statementProxy, statementMethod, statementArgs) -> {
                                                if (statementMethod.getName().equals("executeQuery")
                                                        || statementMethod.getName().equals("execute")) {
                                                    selects.incrementAndGet();
                                                }

                                                try {
                                                    return statementMethod.invoke(statement, statementArgs);
                                                } catch (InvocationTargetException exception) {
                                                    throw exception.getCause();
                                                }
                                            });
                                }
                                return value;
                            } catch (InvocationTargetException exception) {
                                throw exception.getCause();
                            }
                        });
            }
        };
    }

    private static TodoService todoService(Drizzql db) {
        return new TodoService(new TodoRepository(db), new TodoNoteRepository(db));
    }
}
