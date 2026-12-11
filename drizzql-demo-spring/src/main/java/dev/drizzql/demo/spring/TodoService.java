package dev.drizzql.demo.spring;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.jdbc.Transaction;
import dev.drizzql.query.Delete;
import dev.drizzql.query.Insert;
import dev.drizzql.query.Select;
import dev.drizzql.query.Update;
import dev.drizzql.relation.RelationResult;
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

    @Transactional(readOnly = true)
    public List<Todo> list() {
        return db.transaction(tx -> load(tx, todoQuery().orderBy(Schema.Todos.ID.asc())));
    }

    @Transactional(readOnly = true)
    public Optional<Todo> get(long todoId) {
        return db.transaction(tx -> find(tx, todoId));
    }

    @Transactional
    public Todo create(CreateTodoRequest request) {
        String title = requiredText(request == null ? null : request.title(), "Todo title");
        return db.transaction(tx -> {
            TodoRow row = tx.insertReturning(
                    Insert.into(Schema.Todos.TABLE)
                            .set(Schema.Todos.TITLE, title)
                            .set(Schema.Todos.COMPLETED, false)
                            .returning(Schema.Todos.ID, Schema.Todos.TITLE, Schema.Todos.COMPLETED),
                    TodoRow.class).getFirst();
            return new Todo(row.id(), row.title(), row.completed());
        });
    }

    @Transactional
    public Optional<Todo> update(long todoId, UpdateTodoRequest request) {
        if (request == null || (request.title() == null && request.completed() == null)) {
            throw new IllegalArgumentException("At least one todo field is required");
        }
        String title = request.title() == null ? null : requiredText(request.title(), "Todo title");
        return db.transaction(tx -> {
            Update update = Update.table(Schema.Todos.TABLE);
            if (title != null) {
                update = update.set(Schema.Todos.TITLE, title);
            }
            if (request.completed() != null) {
                update = update.set(Schema.Todos.COMPLETED, request.completed());
            }
            if (tx.update(update.where(Schema.Todos.ID.eq(todoId))) == 0) {
                return Optional.empty();
            }
            return find(tx, todoId);
        });
    }

    @Transactional
    public Optional<TodoNote> addNote(long todoId, CreateTodoNoteRequest request) {
        String body = requiredText(request == null ? null : request.body(), "Note body");
        return db.transaction(tx -> {
            if (tx.select(Select.from(Schema.Todos.TABLE)
                            .select(Schema.Todos.ID).where(Schema.Todos.ID.eq(todoId)),
                    (row, rowNumber) -> row.get(Schema.Todos.ID)).isEmpty()) {
                return Optional.empty();
            }
            long id = tx.insertReturning(
                    Insert.into(Schema.TodoNotes.TABLE)
                            .set(Schema.TodoNotes.TODO_ID, todoId)
                            .set(Schema.TodoNotes.BODY, body)
                            .returning(Schema.TodoNotes.ID),
                    Schema.TodoNotes.ID);
            return Optional.of(new TodoNote(id, todoId, body));
        });
    }

    @Transactional
    public boolean delete(long todoId) {
        return db.delete(Delete.from(Schema.Todos.TABLE).where(Schema.Todos.ID.eq(todoId))) > 0;
    }

    private Optional<Todo> find(Transaction tx, long todoId) {
        return load(tx, todoQuery().where(Schema.Todos.ID.eq(todoId))).stream().findFirst();
    }

    private List<Todo> load(Transaction tx, Select query) {
        RelationResult<TodoRow> result = tx.query(query, TodoRow.class)
                .with(Schema.Todos.NOTES)
                .fetch();
        return result.roots().stream()
                .map(todo -> new Todo(todo.id(), todo.title(), todo.completed(),
                        result.related(Schema.Todos.NOTES, todo)))
                .toList();
    }

    private static Select todoQuery() {
        return Select.from(Schema.Todos.TABLE)
                .select(Schema.Todos.ID, Schema.Todos.TITLE, Schema.Todos.COMPLETED);
    }

    private static String requiredText(String text, String label) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return text;
    }
}
