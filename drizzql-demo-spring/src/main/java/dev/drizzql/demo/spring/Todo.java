package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;

public record Todo(
        @Schema(description = "Generated todo identifier", example = "1") long id,
        @Schema(description = "Todo title", example = "Ship the release") String title,
        @Schema(description = "Whether the todo is complete") boolean completed) {
}
