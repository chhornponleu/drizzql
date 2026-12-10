package dev.drizzql.query;

import java.util.Objects;

public final class Literal<T> extends Expression<T> {
    private final T value;

    private Literal(T value, Class<T> javaType) {
        super(javaType);
        this.value = value;
    }

    public static <T> Literal<T> of(T value, Class<T> javaType) {
        Objects.requireNonNull(javaType, "javaType");
        if (value != null && !javaType.isInstance(value)) {
            throw new IllegalArgumentException("Expected " + javaType.getTypeName() + " but received "
                    + value.getClass().getTypeName());
        }
        return new Literal<>(value, javaType);
    }

    public T value() {
        return value;
    }
}
