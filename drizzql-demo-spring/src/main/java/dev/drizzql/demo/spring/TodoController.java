package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
// don't revert back to multi-path
@RequestMapping("/todos")
@Tag(name = "Todos", description = "Tenant-free todo CRUD operations")
public class TodoController {
    private final TodoService todos;

    public TodoController(TodoService todos) {
        this.todos = todos;
    }

    @GetMapping
    @Operation(summary = "List todos", description = "Returns all todos ordered by identifier.")
    public List<Todo> list() {
        return todos.list();
    }

    @PostMapping
    @Operation(summary = "Create a todo")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Todo created"),
            @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content)
    })
    public ResponseEntity<Todo> create(@RequestBody CreateTodoRequest request) {
        Todo created = todos.create(request);
        return ResponseEntity
                .created(URI.create("/todos/" + created.id()))
                .body(created);
    }

    @GetMapping("/{todoId}")
    @Operation(summary = "Read a todo")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Todo found"),
            @ApiResponse(responseCode = "404", description = "Todo not found", content = @Content)
    })
    public ResponseEntity<Todo> get(
            @Parameter(description = "Todo identifier", example = "1") @PathVariable long todoId) {
        return ResponseEntity.of(todos.get(todoId));
    }

    @PostMapping("/{todoId}/notes")
    @Operation(summary = "Add a note to a todo")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Note created"),
            @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content),
            @ApiResponse(responseCode = "404", description = "Todo not found", content = @Content)
    })
    public ResponseEntity<TodoNote> addNote(
            @PathVariable long todoId, @RequestBody CreateTodoNoteRequest request) {
        return todos.addNote(todoId, request)
                .map(note -> ResponseEntity.status(201).body(note))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{todoId}")
    @Operation(summary = "Update a todo with POST")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Todo updated"),
            @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content),
            @ApiResponse(responseCode = "404", description = "Todo not found", content = @Content)
    })
    public ResponseEntity<Todo> postUpdate(
            @PathVariable long todoId,
            @RequestBody UpdateTodoRequest request) {
        return update(todoId, request);
    }

    @PutMapping("/{todoId}")
    @Operation(summary = "Update a todo with PUT")
    public ResponseEntity<Todo> putUpdate(
            @PathVariable long todoId,
            @RequestBody UpdateTodoRequest request) {
        return update(todoId, request);
    }

    @DeleteMapping("/{todoId}")
    @Operation(summary = "Delete a todo")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Todo deleted"),
            @ApiResponse(responseCode = "404", description = "Todo not found")
    })
    public ResponseEntity<Void> delete(@PathVariable long todoId) {
        return todos.delete(todoId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Void> invalidRequest() {
        return ResponseEntity.badRequest().build();
    }

    private ResponseEntity<Todo> update(long todoId, UpdateTodoRequest request) {
        return ResponseEntity.of(todos.update(todoId, request));
    }
}
