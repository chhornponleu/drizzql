package dev.drizzql.query;

import java.util.Objects;

public record Projection<T>(Expression<T> expression, String alias) {
    public Projection {
        Objects.requireNonNull(expression, "expression");
        if (alias != null && alias.isBlank()) {
            throw new IllegalArgumentException("alias must not be blank");
        }
    }

    public static <T> Projection<T> of(Expression<T> expression) {
        return new Projection<>(expression, null);
    }
}
