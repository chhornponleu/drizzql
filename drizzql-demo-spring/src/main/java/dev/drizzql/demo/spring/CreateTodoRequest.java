package dev.drizzql.demo.spring;

import io.swagger.v3.oas.annotations.media.Schema;

public record CreateTodoRequest(
        @Schema(description = "Todo title", example = "Ship the release", requiredMode =
                Schema.RequiredMode.REQUIRED) String title) {
}
