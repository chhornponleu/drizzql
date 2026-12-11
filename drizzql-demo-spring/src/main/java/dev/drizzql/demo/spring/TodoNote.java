package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;

public record TodoNote(
        @Schema(description = "Generated note identifier", example = "1") long id,
        @Schema(description = "Parent todo identifier", example = "1") long todoId,
        @Schema(description = "Note content", example = "Review the documentation") String body) {
}
