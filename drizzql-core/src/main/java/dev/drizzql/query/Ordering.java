package dev.drizzql.query;

import java.util.Objects;

public record Ordering(Expression<?> expression, Direction direction) {
    public Ordering {
        Objects.requireNonNull(expression, "expression");
        Objects.requireNonNull(direction, "direction");
    }

    public enum Direction {
        ASC,
        DESC
    }
}
