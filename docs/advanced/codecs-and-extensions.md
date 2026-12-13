---
layout: docs
title: Codecs and extensions
description: Extend Drizzql JDBC value conversion with codecs while preserving typed schema and dialect metadata.
permalink: /advanced/codecs-and-extensions/
status: supported
toc: true
---

## Support boundary

- **Supported:** custom `JdbcCodec<T>` implementations, precedence rules, and custom `CodecRegistry` instances.
- **Limited:** codecs extend value conversion; they do not add new schema-column constructors or new SQL-expression syntax.
- **Unsupported:** automatic codec discovery, plugin service loading, and raw-SQL builder extensions.

## Default conversion

`CodecRegistry.defaults()` is created by the normal `Drizzql` constructors. It
provides codecs for:

| Java value | Storage behavior |
|---|---|
| Enum | The enum `name()` for `VARCHAR`/`TEXT`; ordinal for `SMALLINT`/`INTEGER` |
| `UUID` | PostgreSQL `UUID`; a string representation on the other dialects |
| `Instant` | UTC offset on PostgreSQL, JDBC timestamp on MySQL, epoch milliseconds on SQLite |
| `String` plus `JSONB` | PostgreSQL JSONB is bound with JDBC `Types.OTHER` |
| Basic values | Strings, booleans, numeric wrappers, `byte[]`, `LocalDate`, and `LocalTime` |

SQL `NULL` is special. It is bound with the column's JDBC type and read as
Java `null` without invoking a codec.

## Implement a codec

A codec receives the Java type, Drizzql `SqlType`, and selected dialect in all
three decisions:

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

For example, a deliberately narrow override for `String`/`VARCHAR` values can
normalize input:

```java
JdbcCodec<String> trimmedVarchar = new JdbcCodec<>() {
    @Override
    public boolean supports(Class<?> javaType, SqlType sqlType, Dialect dialect) {
        return javaType == String.class && sqlType == SqlType.VARCHAR;
    }

    @Override
    public void bind(
            PreparedStatement statement,
            int parameterIndex,
            String value,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        statement.setString(parameterIndex, value.trim());
    }

    @Override
    public String read(
            ResultSet resultSet,
            int columnIndex,
            Class<String> javaType,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        return resultSet.getString(columnIndex);
    }
};
```

## Register a codec

`withCodec(...)` is immutable and prepends the codec:

```java
CodecRegistry codecs = CodecRegistry.defaults()
        .withCodec(trimmedVarchar);

Drizzql db = new Drizzql(
        new DataSourceConnectionManager(dataSource),
        Dialects.POSTGRESQL,
        codecs);
```

The first codec whose `supports(...)` method returns `true` wins. Registries
cache the selected codec for each Java type, SQL type, and dialect ID, so
`supports(...)` should be deterministic.

If a custom codec and a default codec both match, the custom codec wins because
it is registered first. A registry without a matching codec throws
`DataAccessException` during binding or mapping.

## Add codecs and logging together

The full standalone constructor accepts the connection manager, dialect,
registry, and logger:

```java
Drizzql db = new Drizzql(
        new DataSourceConnectionManager(dataSource),
        Dialects.SQLITE,
        codecs,
        queryLogger);
```

Transactions created from this `Drizzql` instance use the same registry and
logger. Spring auto-configuration uses the default registry; applications that
need custom codecs must provide their own `Drizzql` bean.

## Extension contract

Treat codec instances as shared infrastructure:

1. Keep `supports(...)`, `bind(...)`, and `read(...)` thread-safe.
2. Check `sqlType` and `dialect` instead of matching only the Java class.
3. Perform symmetric conversions. Values written by `bind(...)` should round
   trip through `read(...)`.
4. Preserve SQL `NULL`; codecs are not called for it.
5. Throw `SQLException` for driver or conversion failures so Drizzql can wrap
   database failures consistently.
6. Do not rely on registration side effects. Drizzql has no `ServiceLoader`
   or annotation-based codec discovery.

The codec extension point does not add `DISTINCT`, aggregates, grouping,
subqueries, raw fragments, or new `Table` column factories.

See [custom connection manager](custom-connection-manager.md) and
[query logger](query-logger.md) for the other runtime extension points.
