---
layout: docs
title: Prepared statements
description: How Drizzql renders JDBC placeholders, binds typed values, batches compatible statements, and caches prepared statements.
permalink: /database-and-execution/prepared-statements/
status: supported
toc: true
---

Drizzql renders values as JDBC placeholders and executes the query with a
`PreparedStatement`. Identifiers are not placeholders: table, column, schema,
and alias names are quoted by the selected dialect.

For a rendered insert, the `RenderedQuery` contains:

- the SQL text with `?` placeholders;
- ordered `Bind<?>` objects with the value, Java type, SQL type, and source
  expression; and
- any returned columns or generated-key request.

This keeps application values out of generated SQL text.

## Binding

Before execution, each bind is passed to the selected `JdbcCodec`:

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID, Tasks.TITLE)
        .where(Tasks.TITLE.eq("release"));

RenderedQuery rendered = query.render(Dialects.SQLITE);
// SQL: SELECT "tasks"."id", "tasks"."title"
//      FROM "tasks" WHERE "tasks"."title" = ?
```

For a null bind, Drizzql calls `setNull(parameterIndex, sqlType.jdbcType())`
so the Java type and schema SQL type remain known. Non-null values must match
the column/expression type; invalid query-object values fail before preparation
where the typed API can detect them.

## Returned rows and generated keys

`RETURNING` operations execute a prepared query with `executeQuery()`. Mapping
continues while consuming the returned `ResultSet`.

A generated-key insert uses:

```java
connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
```

It requires one inserted row and verifies the requested key column. Drizzql
first looks for the key column's JDBC label. If the driver returns exactly one
column, that single column is accepted even when its label differs.

Generated-key requests cannot accompany returned rows or a conflict action.

## Batch execution

`insertBatch(...)` and `updateBatch(...)` preserve input order in the returned
`int[]`. Consecutive queries can share one prepared statement and JDBC batch
when all of these match:

- rendered SQL;
- bind count;
- each bind's Java type; and
- each bind's SQL type.

A change in SQL or bind shape starts the next group. Drizzql rejects a batch
when a driver returns a different number of update counts than input operations.
Drivers may report `Statement.SUCCESS_NO_INFO` instead of an explicit count.

Batch inserts do not support returned rows or generated-key retrieval. Batch
updates do not support returned rows. Put batch work inside a transaction when
partial completion is not acceptable.

## Statement lifetime

Standalone operations close their prepared statement after one operation.

Inside a transaction, `JdbcOperations` keeps separate access-ordered LRU caches:

- up to 16 ordinary prepared statements; and
- up to 16 generated-key prepared statements.

Cached statements are cleared with `clearParameters()`, reused while the
transaction remains active, and all closed before the connection is released.
The caches are not exposed as configuration and do not span transactions or
connections.

## Logging and security

`QueryLogger.log(...)` receives the rendered SQL and an ordered bind list
before preparation. Do not log the SQL together with unredacted binds if those
values may include credentials, tokens, personal data, or tenant identifiers.
