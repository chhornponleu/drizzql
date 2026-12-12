package dev.drizzql.benchmarks;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;
import dev.drizzql.sql.Dialects;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;
import jakarta.persistence.Query;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.query.MutationQuery;
import org.sqlite.SQLiteDataSource;

interface TodoWorkload extends AutoCloseable {
    void insert(int rows, int batchSize);
    void update(int rows, int batchSize);
    void list(int rows);
    void find(int rows, int batchSize);
    void delete(int rows, int batchSize);
    @Override
    void close();

    static void check(long expectedId, long actualId, String title, boolean completed) {
        if (expectedId != actualId || !("todo-" + expectedId).equals(title) || !completed) {
            throw new IllegalStateException("Incorrect todo returned for id " + expectedId);
        }
    }

    static void requireUpdated(int affected, long id) {
        if (affected != 1) {
            throw new IllegalStateException("Expected one affected row for id " + id + ", got " + affected);
        }
    }
}

final class DrizzqlWorkload implements TodoWorkload {
    private final Drizzql db;
    private final TodoRepository todos;

    DrizzqlWorkload(SQLiteDataSource dataSource) {
        db = new Drizzql(dataSource, Dialects.SQLITE);
        todos = new TodoRepository(db);
    }

    @Override
    public void insert(int rows, int batchSize) {
        batches(rows, batchSize, (start, end) -> db.transaction(tx -> {
            for (long id = start; id <= end; id++) {
                requireInserted(todos.using(tx)
                        .insert(new TodoRow(id, "todo-" + id, false))
                        .execute(), id);
            }
            return null;
        }));
    }

    @Override
    public void update(int rows, int batchSize) {
        batches(rows, batchSize, (start, end) -> db.transaction(tx -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(todos.using(tx)
                        .update()
                        .set(Todos.COMPLETED, true)
                        .where(Todos.ID.eq(id))
                        .execute(), id);
            }
            return null;
        }));
    }

    @Override
    public void list(int rows) {
        List<TodoRow> all = todos.select().orderBy(Todos.ID.asc()).list();
        if (all.size() != rows) {
            throw new IllegalStateException("Expected " + rows + " todos, got " + all.size());
        }
        for (int index = 0; index < all.size(); index++) {
            TodoRow todo = all.get(index);
            TodoWorkload.check(index + 1L, todo.id(), todo.title(), todo.completed());
        }
    }

    @Override
    public void find(int rows, int batchSize) {
        batches(rows, batchSize, (start, end) -> db.transaction(tx -> {
            for (long id = start; id <= end; id++) {
                long expectedId = id;
                TodoRow todo = todos.using(tx).findByKey(id).orElseThrow(
                        () -> new IllegalStateException("Expected one todo for id " + expectedId));
                if (todo.id() != id) {
                    throw new IllegalStateException("Expected one todo for id " + id);
                }
                TodoWorkload.check(id, todo.id(), todo.title(), todo.completed());
            }
            return null;
        }));
    }

    @Override
    public void delete(int rows, int batchSize) {
        batches(rows, batchSize, (start, end) -> db.transaction(tx -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(todos.using(tx)
                        .delete()
                        .where(Todos.ID.eq(id))
                        .execute(), id);
            }
            return null;
        }));
    }

    @Override
    public void close() {
    }

    private static void requireInserted(int affected, long id) {
        TodoWorkload.requireUpdated(affected, id);
    }

    static void batches(int rows, int batchSize, Batch action) {
        for (int start = 1; start <= rows;) {
            int end = (int) Math.min((long) rows, (long) start + batchSize - 1);
            action.run(start, end);
            if (end == rows) {
                break;
            }
            start = end + 1;
        }
    }

    @FunctionalInterface
    interface Batch {
        void run(int start, int end);
    }

    record TodoRow(long id, String title, boolean completed) {
    }

    static final class TodoRepository extends DrizzqlRepository<TodoRow> {
        TodoRepository(Drizzql db) {
            super(db, Todos.TABLE);
        }
    }

    private static final class Todos extends Table {
        static final Todos TABLE = new Todos();
        static final ComparableColumn<Long> ID = TABLE.id;
        static final StringColumn TITLE = TABLE.title;
        static final Column<Boolean> COMPLETED = TABLE.completed;
        static final Key PRIMARY_KEY = TABLE.key;
        private final ComparableColumn<Long> id;
        private final StringColumn title;
        private final Column<Boolean> completed;
        private final Key key;

        private Todos() {
            super("todos");
            id = bigintColumn("id", false);
            title = varcharColumn("title", false);
            completed = booleanColumn("completed", false);
            key = primaryKey(id);
        }
    }
}

abstract class OrmWorkload implements TodoWorkload {
    private static final String LIST = "from BenchmarkTodo t order by t.id";
    private static final String UPDATE = "update BenchmarkTodo t set t.completed = true where t.id = :id";
    private static final String DELETE = "delete from BenchmarkTodo t where t.id = :id";

    static Map<String, Object> settings(SQLiteDataSource dataSource) {
        return Map.of(
                "hibernate.connection.datasource", dataSource,
                "hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect",
                "hibernate.hbm2ddl.auto", "none",
                "hibernate.show_sql", "false",
                "hibernate.jdbc.batch_size", "0",
                "hibernate.cache.use_second_level_cache", "false",
                "hibernate.cache.use_query_cache", "false");
    }

    abstract void transaction(Consumer<Unit> action);
    abstract List<TodoEntity> listEntities();

    @Override
    public void insert(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(unit -> {
            for (long id = start; id <= end; id++) {
                unit.persist(new TodoEntity(id));
            }
        }));
    }

    @Override
    public void update(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(unit -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(unit.update(id), id);
            }
        }));
    }

    @Override
    public void list(int rows) {
        List<TodoEntity> todos = listEntities();
        if (todos.size() != rows) {
            throw new IllegalStateException("Expected " + rows + " todos, got " + todos.size());
        }
        for (int index = 0; index < todos.size(); index++) {
            TodoEntity todo = todos.get(index);
            TodoWorkload.check(index + 1L, todo.id, todo.title, todo.completed);
        }
    }

    @Override
    public void find(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(unit -> {
            for (long id = start; id <= end; id++) {
                TodoEntity todo = unit.find(id);
                if (todo == null) {
                    throw new IllegalStateException("Missing todo id " + id);
                }
                TodoWorkload.check(id, todo.id, todo.title, todo.completed);
            }
        }));
    }

    @Override
    public void delete(int rows, int batchSize) {
        DrizzqlWorkload.batches(rows, batchSize, (start, end) -> transaction(unit -> {
            for (long id = start; id <= end; id++) {
                TodoWorkload.requireUpdated(unit.delete(id), id);
            }
        }));
    }

    interface Unit {
        void persist(TodoEntity todo);
        TodoEntity find(long id);
        int update(long id);
        int delete(long id);
    }

    static final class Hibernate extends OrmWorkload {
        private final SessionFactory factory;

        Hibernate(SQLiteDataSource dataSource) {
            Configuration configuration = new Configuration().addAnnotatedClass(TodoEntity.class);
            configuration.getProperties().putAll(settings(dataSource));
            factory = configuration.buildSessionFactory();
        }

        @Override
        void transaction(Consumer<Unit> action) {
            try (Session session = factory.openSession()) {
                var tx = session.beginTransaction();
                try {
                    action.accept(new Unit() {
                        private MutationQuery update;
                        private MutationQuery delete;
                        public void persist(TodoEntity todo) { session.persist(todo); }
                        public TodoEntity find(long id) { return session.find(TodoEntity.class, id); }
                        public int update(long id) {
                            if (update == null) update = session.createMutationQuery(UPDATE);
                            return update.setParameter("id", id).executeUpdate();
                        }
                        public int delete(long id) {
                            if (delete == null) delete = session.createMutationQuery(DELETE);
                            return delete.setParameter("id", id).executeUpdate();
                        }
                    });
                    tx.commit();
                } catch (RuntimeException | Error exception) {
                    if (tx.isActive()) tx.rollback();
                    throw exception;
                }
            }
        }

        @Override
        List<TodoEntity> listEntities() {
            try (Session session = factory.openSession()) {
                return session.createSelectionQuery(LIST, TodoEntity.class).getResultList();
            }
        }

        @Override
        public void close() { factory.close(); }
    }

    static final class Jpa extends OrmWorkload {
        private final EntityManagerFactory factory;

        Jpa(SQLiteDataSource dataSource) {
            factory = Persistence.createEntityManagerFactory("todo-benchmark", settings(dataSource));
        }

        @Override
        void transaction(Consumer<Unit> action) {
            EntityManager manager = factory.createEntityManager();
            try {
                EntityTransaction tx = manager.getTransaction();
                tx.begin();
                try {
                    action.accept(new Unit() {
                        private Query update;
                        private Query delete;
                        public void persist(TodoEntity todo) { manager.persist(todo); }
                        public TodoEntity find(long id) { return manager.find(TodoEntity.class, id); }
                        public int update(long id) {
                            if (update == null) update = manager.createQuery(UPDATE);
                            return update.setParameter("id", id).executeUpdate();
                        }
                        public int delete(long id) {
                            if (delete == null) delete = manager.createQuery(DELETE);
                            return delete.setParameter("id", id).executeUpdate();
                        }
                    });
                    tx.commit();
                } catch (RuntimeException | Error exception) {
                    if (tx.isActive()) tx.rollback();
                    throw exception;
                }
            } finally {
                manager.close();
            }
        }

        @Override
        List<TodoEntity> listEntities() {
            EntityManager manager = factory.createEntityManager();
            try {
                return manager.createQuery(LIST, TodoEntity.class).getResultList();
            } finally {
                manager.close();
            }
        }

        @Override
        public void close() { factory.close(); }
    }
}
