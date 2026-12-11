package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;

public record CreateTodoNoteRequest(
        @Schema(description = "Note content", example = "Review the documentation",
                requiredMode = Schema.RequiredMode.REQUIRED) String body) {
}
