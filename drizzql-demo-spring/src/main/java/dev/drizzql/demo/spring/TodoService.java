package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TodoService {
        private final Drizzql db;

        public TodoService(Drizzql db) {
                this.db = db;
        }

        public List<Todo> list() {
                return db.select(
                                Select.from(Schema.Todos.TABLE)
                                                .select(Schema.Todos.ID, Schema.Todos.TITLE, Schema.Todos.COMPLETED)
                                                .orderBy(Schema.Todos.ID.asc()),
                                Todo.class);
        }

        public Optional<Todo> get(long todoId) {
                return db.select(
                                Select.from(Schema.Todos.TABLE)
                                                .select(Schema.Todos.ID, Schema.Todos.TITLE, Schema.Todos.COMPLETED)
                                                .where(Schema.Todos.ID.eq(todoId)),
                                Todo.class)
                                .stream()
                                .findFirst();
        }

        @Transactional
        public Todo create(CreateTodoRequest request) {
                String title = requiredTitle(request == null ? null : request.title());
                return db.transaction(tx -> {
                        return tx.insertReturning(
                                        Insert.into(Schema.Todos.TABLE)
                                                        .set(Schema.Todos.TITLE, title)
                                                        .set(Schema.Todos.COMPLETED, false)
                                                        .returning(
                                                                        Schema.Todos.ID,
                                                                        Schema.Todos.TITLE,
                                                                        Schema.Todos.COMPLETED),
                                        Todo.class)
                                        .getFirst();
                });
        }

        @Transactional
        public Optional<Todo> update(long todoId, UpdateTodoRequest request) {
                if (request == null || (request.title() == null && request.completed() == null)) {
                        throw new IllegalArgumentException("At least one todo field is required");
                }
                String title = request.title() == null ? null : requiredTitle(request.title());
                return db.transaction(tx -> {
                        if (tx.select(
                                        Select.from(Schema.Todos.TABLE)
                                                        .select(Schema.Todos.ID)
                                                        .where(Schema.Todos.ID.eq(todoId)),
                                        (row, rowNumber) -> row.get(Schema.Todos.ID))
                                        .isEmpty()) {
                                return Optional.empty();
                        }

                        Update update = Update.table(Schema.Todos.TABLE);
                        if (title != null) {
                                update = update.set(Schema.Todos.TITLE, title);
                        }
                        if (request.completed() != null) {
                                update = update.set(Schema.Todos.COMPLETED, request.completed());
                        }
                        tx.update(update.where(Schema.Todos.ID.eq(todoId)));

                        return tx.select(
                                        Select.from(Schema.Todos.TABLE)
                                                        .select(
                                                                        Schema.Todos.ID,
                                                                        Schema.Todos.TITLE,
                                                                        Schema.Todos.COMPLETED)
                                                        .where(Schema.Todos.ID.eq(todoId)),
                                        Todo.class)
                                        .stream()
                                        .findFirst();
                });
        }

        @Transactional
        public boolean delete(long todoId) {
                return db.delete(
                                Delete.from(Schema.Todos.TABLE)
                                                .where(Schema.Todos.ID.eq(todoId))) > 0;
        }

        private static String requiredTitle(String title) {
                if (title == null || title.isBlank()) {
                        throw new IllegalArgumentException("Todo title must not be blank");
                }
                return title;
        }
}
