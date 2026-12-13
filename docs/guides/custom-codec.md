---
layout: docs
title: Custom codec
description: Override a supported Drizzql JDBC representation with a custom JdbcCodec registered ahead of defaults.
permalink: /guides/custom-codec/
status: supported
toc: true
---

A custom `JdbcCodec` changes binding and reading for an existing Java type,
`SqlType`, and dialect combination. `CodecRegistry.withCodec(...)` prepends it
to the defaults.

## Store an enum in lowercase text

Use the standard enum table declaration:

```java
enum TaskStatus {
    OPEN,
    DONE
}

status = enumColumn("status", TaskStatus.class, false);
```

Override its default `Enum.name()` codec:

```java
final class TaskStatusCodec implements JdbcCodec<TaskStatus> {
    @Override
    public boolean supports(
            Class<?> javaType,
            SqlType sqlType,
            Dialect dialect) {
        return javaType == TaskStatus.class
                && (sqlType == SqlType.VARCHAR
                    || sqlType == SqlType.TEXT);
    }

    @Override
    public void bind(
            PreparedStatement statement,
            int parameterIndex,
            TaskStatus value,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        statement.setString(
                parameterIndex,
                value.name().toLowerCase(Locale.ROOT));
    }

    @Override
    public TaskStatus read(
            ResultSet resultSet,
            int columnIndex,
            Class<TaskStatus> javaType,
            SqlType sqlType,
            Dialect dialect) throws SQLException {
        return TaskStatus.valueOf(
                resultSet.getString(columnIndex)
                        .toUpperCase(Locale.ROOT));
    }
}
```

The registry handles SQL `NULL` before calling `read(...)`; a nullable
application value therefore does not need a separate null branch in this
method.

## Register before constructing Drizzql

```java
CodecRegistry codecs = CodecRegistry.defaults()
        .withCodec(new TaskStatusCodec());

Drizzql db = new Drizzql(
        new DataSourceConnectionManager(dataSource),
        Dialects.SQLITE,
        codecs,
        QueryLogger.none());
```

The new codec is selected first. Codec selection is cached by Java type, SQL
type, and dialect ID, so construct the intended registry before the first
operation.

## Throw JDBC failures through the interface

`bind(...)` and `read(...)` declare `SQLException`. Preserve driver exceptions
and let Drizzql wrap operation failures as `DataAccessException`. Use
`IllegalArgumentException` only for application-invalid values that should be
handled as configuration/programming errors.

Keep codecs stateless and thread-safe because one `CodecRegistry` and
`Drizzql` are expected to be shared.

## Current customization boundary

The public `Table` helpers expose a finite set of Java/SQL types. A custom
codec can override behavior for a supported column representation, such as
the enum example, `UUID`, `Instant`, or string-backed JSON. It cannot create a
new public `Column<DomainType>` by itself because `Column` construction is
package-private.

The starter has no `CodecRegistry` bean/property hook. A custom-codec Spring
application that supplies its own `Drizzql` bean must also decide how to retain
Spring transaction participation; `SpringManagedDrizzql` currently constructs
with the default registry.

