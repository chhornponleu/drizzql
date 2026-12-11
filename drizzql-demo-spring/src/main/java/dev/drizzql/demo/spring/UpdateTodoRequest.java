package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;

public record UpdateTodoRequest(
        @Schema(description = "New todo title; omit to keep the current title",
                example = "Ship the release") String title,
        @Schema(description = "New completion state; omit to keep the current state",
                example = "true") Boolean completed) {
}
