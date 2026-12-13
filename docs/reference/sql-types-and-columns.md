---
layout: docs
title: SQL types and columns
description: Reference for Drizzql SqlType values, Table column factories, nullability, and codec storage.
permalink: /reference/sql-types-and-columns/
status: limited
toc: true
---

## Support boundary

- **Supported:** the listed `Table` column factories, nullability metadata, generated/default markers, and core codecs.
- **Limited:** the `SqlType` enum contains values for which the current protected `Table` API has no direct convenience factory.
- **Unsupported:** arbitrary Java value classes as columns without both a reachable `Column<T>` definition and a matching `JdbcCodec<T>`.

## Table column factories

`Table` exposes these protected declaration helpers:

| Helper | Java type / column class | SQL type |
|---|---|---|
| `booleanColumn(name, nullable)` | `Boolean` / `Column<Boolean>` | `BOOLEAN` |
| `smallintColumn(name, nullable)` | `Short` / `ComparableColumn<Short>` | `SMALLINT` |
| `integerColumn(name, nullable)` | `Integer` / `ComparableColumn<Integer>` | `INTEGER` |
| `bigintColumn(name, nullable)` | `Long` / `ComparableColumn<Long>` | `BIGINT` |
| `generatedBigintColumn(name)` | `Long`, generated, non-null | `BIGINT` |
| `varcharColumn(name, nullable)` | `String` / `StringColumn` | `VARCHAR` |
| `timestampColumn(name, nullable)` | `Instant` | `TIMESTAMP` |
| `defaultedTimestampColumn(name)` | `Instant`, defaulted, non-null | `TIMESTAMP` |
| `uuidColumn(name, nullable)` | `UUID` | `UUID` |
| `enumColumn(name, enumClass, nullable)` | Enum / `Column<E>` | `VARCHAR` |
| `jsonbColumn(name, nullable)` | `String` | `JSONB` |

The boolean argument is SQL nullability: `true` means nullable. It is
independent of whether the entity property uses a primitive or boxed Java type.

```java
private final ComparableColumn<Long> id;
private final StringColumn title;
private final Column<Instant> createdAt;

id = generatedBigintColumn("id");
title = varcharColumn("title", false);
createdAt = defaultedTimestampColumn("created_at");
```

## SqlType reference

| `SqlType` | Declared Java class | JDBC type |
|---|---|---:|
| `BOOLEAN` | `Boolean` | `Types.BOOLEAN` |
| `SMALLINT` | `Short` | `Types.SMALLINT` |
| `INTEGER` | `Integer` | `Types.INTEGER` |
| `BIGINT` | `Long` | `Types.BIGINT` |
| `DECIMAL` | `Number` | `Types.DECIMAL` |
| `REAL` | `Float` | `Types.REAL` |
| `DOUBLE` | `Double` | `Types.DOUBLE` |
| `VARCHAR` | `String` | `Types.VARCHAR` |
| `TEXT` | `String` | `Types.LONGVARCHAR` |
| `BINARY` | `byte[]` | `Types.BINARY` |
| `DATE` | `LocalDate` | `Types.DATE` |
| `TIME` | `LocalTime` | `Types.TIME` |
| `TIMESTAMP` | `Instant` | `Types.TIMESTAMP_WITH_TIMEZONE` |
| `UUID` | `UUID` | `Types.OTHER` |
| `JSONB` | `String` | `Types.OTHER` |

`SqlType.infer(Class<?>)` recognizes `Boolean`, `Short`, `Integer`, `Long`,
`Number` subclasses, `String`, `byte[]`, `LocalDate`, `LocalTime`, `Instant`,
and `UUID`. In the current implementation, the generic `Number` branch comes
before `Float` and `Double`, so inferred `Float` and `Double` classes follow
the `DECIMAL` branch.

The current protected `Table` factories do not directly construct `DECIMAL`,
`REAL`, `DOUBLE`, `TEXT`, `BINARY`, `DATE`, or `TIME` columns.

The broad `Number` class used by `DECIMAL` is metadata, not a promise that the
default codec maps an arbitrary `Number` implementation. Use one of the
concrete supported column factories unless the core schema surface is extended.

## Default runtime storage

The built-in codecs provide:

| Value | PostgreSQL | MySQL 8.4 | SQLite |
|---|---|---|---|
| UUID | Native `UUID` | String in `CHAR(36)`-style storage | Text |
| `Instant` | UTC offset object | JDBC timestamp / database timestamp value | Epoch milliseconds |
| Enum from `enumColumn` | Name string | Name string | Name string |
| JSONB | PostgreSQL `JSONB` | Unsupported | Unsupported |
| Boolean | Driver/JDBC boolean | Driver/JDBC boolean | JDBC value backed by SQLite integer |

JSONB runtime conversion is selected only when the dialect ID is PostgreSQL.
`JSONB` is also emitted by Schema Kit for PostgreSQL and as `TEXT` for the
other generators, but that does not make Drizzql's JSONB codec portable.

## Generated and default metadata

Any owned column can be marked with `markGenerated(column)` or
`markDefaulted(column)`. Repository insertion uses this metadata:

- generated columns are omitted unless explicitly included;
- null defaulted columns are omitted;
- non-null defaulted columns are inserted;
- explicit `includeGenerated(...)` requires a non-null value.

This metadata is not a database migration by itself. The current Schema Kit DDL
generator does not emit identity/default clauses from these markers.

## Aliases and column identity

`Table.as("alias")` produces a different `Table` instance and rebinds its
columns. It preserves generated/default and primary-key metadata, but the
repository must still be bound to the original table, not an alias.

```java
Table assignee = Tasks.TABLE.as("assignee");
Column<Long> assigneeId = assignee.column(Tasks.ID);
```

Use identity-equivalent rebound columns in the query. Passing the original
`Tasks.ID` in a condition attached to the alias is an unbound-table error.

## Mapping SQL null

Schema `nullable` metadata controls repository insertion validation. A
non-null column cannot receive an explicit Java `null` through repository
mapping unless it is generated or a null-defaulted value is omitted.

When reading, SQL `NULL` becomes Java `null`. It is a mapping error if the
target is a primitive record component or bean property. Use a boxed Java type
for nullable values.
