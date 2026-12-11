package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record Todo(
        @Schema(description = "Generated todo identifier", example = "1") long id,
        @Schema(description = "Todo title", example = "Ship the release") String title,
        @Schema(description = "Whether the todo is complete") boolean completed,
        @Schema(description = "Notes belonging to this todo") List<TodoNote> notes) {
    public Todo {
        notes = List.copyOf(notes);
    }

    public Todo(long id, String title, boolean completed) {
        this(id, title, completed, List.of());
    }
}
