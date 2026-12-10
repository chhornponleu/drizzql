package dev.drizzql.schema;

import java.sql.Types;
import java.time.Instant;
import java.util.UUID;

public enum SqlType {
    BOOLEAN(Boolean.class, Types.BOOLEAN),
    SMALLINT(Short.class, Types.SMALLINT),
    INTEGER(Integer.class, Types.INTEGER),
    BIGINT(Long.class, Types.BIGINT),
    DECIMAL(Number.class, Types.DECIMAL),
    REAL(Float.class, Types.REAL),
    DOUBLE(Double.class, Types.DOUBLE),
    VARCHAR(String.class, Types.VARCHAR),
    TEXT(String.class, Types.LONGVARCHAR),
    BINARY(byte[].class, Types.BINARY),
    DATE(java.time.LocalDate.class, Types.DATE),
    TIME(java.time.LocalTime.class, Types.TIME),
    TIMESTAMP(Instant.class, Types.TIMESTAMP_WITH_TIMEZONE),
    UUID(UUID.class, Types.OTHER),
    JSONB(String.class, Types.OTHER);

    private final Class<?> javaType;
    private final int jdbcType;

    SqlType(Class<?> javaType, int jdbcType) {
        this.javaType = javaType;
        this.jdbcType = jdbcType;
    }

    public Class<?> javaType() {
        return javaType;
    }

    public int jdbcType() {
        return jdbcType;
    }

    public static SqlType infer(Class<?> javaType) {
        if (javaType == Boolean.class) {
            return BOOLEAN;
        }
        if (javaType == Short.class) {
            return SMALLINT;
        }
        if (javaType == Integer.class) {
            return INTEGER;
        }
        if (javaType == Long.class) {
            return BIGINT;
        }
        if (Number.class.isAssignableFrom(javaType)) {
            return DECIMAL;
        }
        if (javaType == Float.class) {
            return REAL;
        }
        if (javaType == Double.class) {
            return DOUBLE;
        }
        if (javaType == String.class) {
            return VARCHAR;
        }
        if (javaType == byte[].class) {
            return BINARY;
        }
        if (javaType == java.time.LocalDate.class) {
            return DATE;
        }
        if (javaType == java.time.LocalTime.class) {
            return TIME;
        }
        if (javaType == Instant.class) {
            return TIMESTAMP;
        }
        if (javaType == UUID.class) {
            return UUID;
        }
        throw new IllegalArgumentException("No SQL type is registered for " + javaType.getTypeName());
    }
}
