package dev.drizzql.demo.spring;

import dev.drizzql.relation.RelationResult;
import dev.drizzql.repository.RepositorySelect;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TodoService {
    private final TodoRepository todos;
    private final TodoNoteRepository notes;

    public TodoService(TodoRepository todos, TodoNoteRepository notes) {
        this.todos = todos;
        this.notes = notes;
    }

    @Transactional(readOnly = true)
    public List<Todo> list() {
        return load(todos.select().orderBy(Schema.Todos.ID.asc()));
    }

    @Transactional(readOnly = true)
    public Optional<Todo> get(long todoId) {
        return find(todoId);
    }

    @Transactional
    public Todo create(CreateTodoRequest request) {
        String title = requiredText(request == null ? null : request.title(), "Todo title");
        TodoRow row = todos.insert(new TodoRow(0, title, false)).returning();
        return new Todo(row.id(), row.title(), row.completed());
    }

    @Transactional
    public Optional<Todo> update(long todoId, UpdateTodoRequest request) {
        if (request == null || (request.title() == null && request.completed() == null)) {
            throw new IllegalArgumentException("At least one todo field is required");
        }
        String title = request.title() == null ? null : requiredText(request.title(), "Todo title");
        var update = todos.update();
        if (title != null) {
            update = update.set(Schema.Todos.TITLE, title);
        }
        if (request.completed() != null) {
            update = update.set(Schema.Todos.COMPLETED, request.completed());
        }
        if (update.where(Schema.Todos.ID.eq(todoId)).execute() == 0) {
            return Optional.empty();
        }
        return find(todoId);
    }

    @Transactional
    public Optional<TodoNote> addNote(long todoId, CreateTodoNoteRequest request) {
        String body = requiredText(request == null ? null : request.body(), "Note body");
        if (todos.findByKey(todoId).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(notes.insert(new TodoNote(null, todoId, body)).returning());
    }

    @Transactional
    public boolean delete(long todoId) {
        return todos.delete().where(Schema.Todos.ID.eq(todoId)).execute() > 0;
    }

    private Optional<Todo> find(long todoId) {
        return load(todos.select().where(Schema.Todos.ID.eq(todoId))).stream().findFirst();
    }

    private List<Todo> load(RepositorySelect<TodoRow> query) {
        RelationResult<TodoRow> result = query.with(TodoRelations.NOTES).fetch();
        return result.roots().stream()
                .map(todo -> new Todo(todo.id(), todo.title(), todo.completed(),
                        result.related(TodoRelations.NOTES, todo)))
                .toList();
    }

    private static String requiredText(String text, String label) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return text;
    }
}
