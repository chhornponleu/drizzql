package dev.drizzql.query;

import dev.drizzql.schema.SqlType;
import java.util.Objects;

public record Bind<T>(
        Object value,
        Class<T> javaType,
        SqlType sqlType,
        Expression<?> source) {
    public Bind {
        Objects.requireNonNull(javaType, "javaType");
        Objects.requireNonNull(sqlType, "sqlType");
        Objects.requireNonNull(source, "source");
    }
}
