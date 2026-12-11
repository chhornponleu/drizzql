package dev.drizzql.benchmarks;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.sqlite.SQLiteDataSource;
import org.springframework.transaction.support.TransactionTemplate;

final class JdbcTemplateWorkload implements TodoWorkload {
    private static final RowMapper<Todo> TODOS = (rs, row) ->
            new Todo(rs.getLong(1), rs.getString(2), rs.getBoolean(3));

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    JdbcTemplateWorkload(SQLiteDataSource dataSource) {
        jdbc = new JdbcTemplate(dataSource);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    private void transaction(Runnable action) {
        transactions.executeWithoutResult(status -> action.run());
    }

    @Override
    public void insert(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(() -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(jdbc.update(
                        "INSERT INTO todos (id, title, completed) VALUES (?, ?, ?)", id, "todo-" + id, false), id);
            }
        }));
    }

    @Override
    public void update(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(() -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(jdbc.update("UPDATE todos SET completed = 1 WHERE id = ?", id), id);
            }
        }));
    }

    @Override
    public void list(int rows) {
        List<Todo> todos = jdbc.query("SELECT id, title, completed FROM todos ORDER BY id", TODOS);
        if (todos.size() != rows) {
            throw new IllegalStateException("Expected " + rows + " todos, got " + todos.size());
        }
        for (int index = 0; index < todos.size(); index++) {
            Todo todo = todos.get(index);
            TodoWorkload.check(index + 1L, todo.id(), todo.title(), todo.completed());
        }
    }

    @Override
    public void find(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(() -> {
            for (long id = start; id <= end; id++) {
                List<Todo> result = jdbc.query("SELECT id, title, completed FROM todos WHERE id = ?", TODOS, id);
                if (result.size() != 1) {
                    throw new IllegalStateException("Expected one todo for id " + id);
                }
                Todo todo = result.getFirst();
                TodoWorkload.check(id, todo.id(), todo.title(), todo.completed());
            }
        }));
    }

    @Override
    public void delete(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(() -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(jdbc.update("DELETE FROM todos WHERE id = ?", id), id);
            }
        }));
    }

    @Override
    public void close() {
    }

    private record Todo(long id, String title, boolean completed) {
    }
}
