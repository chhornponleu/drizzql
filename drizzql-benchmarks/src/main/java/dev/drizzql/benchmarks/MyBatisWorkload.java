package dev.drizzql.benchmarks;

import java.util.List;
import java.util.function.Consumer;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.sqlite.SQLiteDataSource;

final class MyBatisWorkload implements TodoWorkload {
    private final SqlSessionFactory factory;

    MyBatisWorkload(SQLiteDataSource dataSource) {
        Configuration configuration = new Configuration(
                new Environment("benchmark", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(TodoMapper.class);
        factory = new SqlSessionFactoryBuilder().build(configuration);
    }

    private void transaction(Consumer<TodoMapper> action) {
        try (SqlSession session = factory.openSession(false)) {
            action.accept(session.getMapper(TodoMapper.class));
            session.commit();
        }
    }

    @Override
    public void insert(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(mapper -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(mapper.insert(id, "todo-" + id, false), id);
            }
        }));
    }

    @Override
    public void update(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(mapper -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(mapper.complete(id), id);
            }
        }));
    }

    @Override
    public void list(int rows) {
        List<Todo> todos;
        try (SqlSession session = factory.openSession(true)) {
            todos = session.getMapper(TodoMapper.class).list();
        }
        if (todos.size() != rows) {
            throw new IllegalStateException("Expected " + rows + " todos, got " + todos.size());
        }
        for (int index = 0; index < todos.size(); index++) {
            Todo todo = todos.get(index);
            TodoWorkload.check(index + 1L, todo.id, todo.title, todo.completed);
        }
    }

    @Override
    public void find(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(mapper -> {
            for (long id = start; id <= end; id++) {
                Todo todo = mapper.find(id);
                if (todo == null) {
                    throw new IllegalStateException("Missing todo id " + id);
                }
                TodoWorkload.check(id, todo.id, todo.title, todo.completed);
            }
        }));
    }

    @Override
    public void delete(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(mapper -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(mapper.delete(id), id);
            }
        }));
    }

    @Override
    public void close() {
    }

    public static final class Todo {
        private long id;
        private String title;
        private boolean completed;
    }

    public interface TodoMapper {
        @Insert("INSERT INTO todos (id, title, completed) VALUES (#{id}, #{title}, #{completed})")
        int insert(@Param("id") long id, @Param("title") String title, @Param("completed") boolean completed);

        @Update("UPDATE todos SET completed = 1 WHERE id = #{id}")
        int complete(@Param("id") long id);

        @Select("SELECT id, title, completed FROM todos ORDER BY id")
        List<Todo> list();

        @Select("SELECT id, title, completed FROM todos WHERE id = #{id}")
        Todo find(@Param("id") long id);

        @Delete("DELETE FROM todos WHERE id = #{id}")
        int delete(@Param("id") long id);
    }
}
