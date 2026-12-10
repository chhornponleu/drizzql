package dev.drizzql.query;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

public abstract class Expression<T> {
    private final Class<T> javaType;

    protected Expression(Class<T> javaType) {
        this.javaType = Objects.requireNonNull(javaType, "javaType");
    }

    public final Class<T> javaType() {
        return javaType;
    }

    public final Condition eq(T value) {
        if (value == null) {
            throw new IllegalArgumentException("Use isNull() instead of comparing to null");
        }
        return Condition.eq(this, Literal.of(value, javaType));
    }

    public final Condition eq(Expression<T> other) {
        return Condition.eq(this, Objects.requireNonNull(other, "other"));
    }

    public final Condition notEq(T value) {
        if (value == null) {
            throw new IllegalArgumentException("Use isNotNull() instead of comparing to null");
        }
        return Condition.notEq(this, Literal.of(value, javaType));
    }

    public final Condition notEq(Expression<T> other) {
        return Condition.notEq(this, Objects.requireNonNull(other, "other"));
    }

    @SafeVarargs
    public final Condition in(T... values) {
        return Condition.in(this, javaType, List.of(values));
    }

    public final Condition in(Collection<? extends T> values) {
        return Condition.in(this, javaType, Objects.requireNonNull(values, "values"));
    }

    public final Condition isNull() {
        return Condition.nullTest(this, true);
    }

    public final Condition isNotNull() {
        return Condition.nullTest(this, false);
    }

    public final Ordering asc() {
        return new Ordering(this, Ordering.Direction.ASC);
    }

    public final Ordering desc() {
        return new Ordering(this, Ordering.Direction.DESC);
    }

    public final Projection<T> as(String alias) {
        return new Projection<>(this, alias);
    }
}
