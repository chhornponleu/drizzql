---
layout: docs
title: Codecs
description: Built-in JDBC codecs for enums, UUID, Instant, JSONB, and basic values, plus JdbcCodec extension rules.
permalink: /database-and-execution/codecs/
status: supported
toc: true
---

A `JdbcCodec<T>` controls how one Java type and `SqlType` pair is bound to and
read from JDBC for a dialect. Drizzql selects and memoizes the first matching
codec in a `CodecRegistry`.

## Default registry

`CodecRegistry.defaults()` installs codecs in this order:

1. enum;
2. UUID;
3. `Instant`;
4. PostgreSQL JSONB;
5. basic JDBC values.

For a null value, the registry calls
`PreparedStatement.setNull(index, sqlType.jdbcType())` without selecting a
codec.

## Built-in representations

| Java value | Drizzql SQL type | Bind/read behavior |
| --- | --- | --- |
| Enum | `VARCHAR`/`TEXT` | `name()` and `Enum.valueOf(...)` |
| Enum | `INTEGER`/`SMALLINT` | ordinal and range-checked enum constant |
| `UUID` | `UUID` | Native JDBC object on PostgreSQL; canonical text elsewhere |
| `Instant` | `TIMESTAMP` | UTC offset on PostgreSQL; epoch milliseconds on SQLite; JDBC `Timestamp` on MySQL |
| `String` | `JSONB` on PostgreSQL | `setObject(..., Types.OTHER)` and `getString(...)` |
| `String`, `Boolean`, `Short`, `Integer`, `Long`, `Float`, `Double` | matching basic SQL type | JDBC object binding and typed getter |
| `byte[]`, `LocalDate`, `LocalTime` | `BINARY`, `DATE`, `TIME` | JDBC byte/date/time getters |

The `Table.enumColumn(...)` helper creates a `VARCHAR` enum column. A separate
integer enum column would require a compatible `Column` implementation in the
schema package; the public table helpers currently expose the text form.

JSONB has a dedicated codec only for PostgreSQL. The compatibility matrix does
not support Drizzql JSONB semantics on MySQL or SQLite.

## Implement `JdbcCodec`

The extension interface is:

```java
public interface JdbcCodec<T> {
    boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect);

    void bind(
            PreparedStatement statement,
            int parameterIndex,
            T value,
            SqlType sqlType,
            Dialect dialect) throws SQLException;

    T read(
            ResultSet resultSet,
            int columnIndex,
            Class<T> javaType,
            SqlType sqlType,
            Dialect dialect) throws SQLException;
}
```

Add a codec before constructing `Drizzql`:

```java
CodecRegistry codecs = CodecRegistry.defaults()
        .withCodec(new TaskStatusCodec());

Drizzql db = new Drizzql(
        new DataSourceConnectionManager(dataSource),
        Dialects.POSTGRESQL,
        codecs);
```

`withCodec(...)` prepends the codec, so an application codec can override the
default for the same supported triple. Registries are immutable; changing one
does not mutate another.

The `Drizzql(DataSource, Dialect, ...)` overloads do not accept a codec registry.
Use `DataSourceConnectionManager` (or a custom `ConnectionManager`) for a
custom-codec `Drizzql`. The Spring auto-configuration currently selects the
default registry and has no `CodecRegistry` property or bean hook.

## Codec failures

- A missing supported codec raises `DataAccessException` during operation setup.
- SQL exceptions from `bind(...)` or `read(...)` are wrapped with the operation
  and SQL text.
- A codec should treat a null database value as the registry's responsibility;
  the registry returns null before calling `read(...)`.
- Cached selections are keyed by Java class, `SqlType`, and dialect ID. Build and
  register codecs before executing queries.

See [Custom codec](../guides/custom-codec.md) for a complete override of enum
text storage.
