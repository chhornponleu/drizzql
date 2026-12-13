---
layout: docs
title: SQLite
description: SQLite JDBC storage representations, returning support, bind budgets, and connection caveats in Drizzql.
permalink: /database-and-execution/sqlite/
status: supported
toc: true
---

Use `Dialects.SQLITE`. The repository pins
`org.xerial:sqlite-jdbc:3.49.1.0`; SQLite is embedded rather than run from a
server image.

## Dialect capabilities

| Behavior | SQLite |
| --- | --- |
| Identifier quoting | Double quotes |
| Pagination | `LIMIT ? OFFSET ?` |
| `INSERT`/`UPDATE`/`DELETE RETURNING` | Supported |
| JDBC generated keys | Supported |
| Conflict syntax | `ON CONFLICT` |
| Conflict update target | Optional in the dialect model |
| Relation bind budget | 999 |

The relation loader automatically splits child lookups before the 999-bind
budget is exhausted. That budget accounts for the query's existing `WHERE` and
join binds plus one value per key component.

## Physical representations

The tested SQLite demos and TCK-style fixtures use:

```sql
CREATE TABLE tasks (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  status TEXT NOT NULL,
  external_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
```

- `UUID` is stored as text and parsed with `UUID.fromString(...)`.
- `Instant` is stored as epoch milliseconds (`INTEGER`).
- Enum values are stored by `Enum.name()` in text columns.
- Boolean values use the driver's JDBC boolean/integer conversion.
- JSONB has no dedicated SQLite implementation in Drizzql.

`generatedBigintColumn(...)` tells Drizzql how repository inserts treat a value.
It does not create `AUTOINCREMENT` or change a table. Keep the generated-key
behavior in the physical migration in sync with the table definition.

## Return and conflict behavior

SQLite supports `returning(...)` for inserts, updates, and deletes. A simple
repository insert can therefore use:

```java
Task created = tasks.insert(input).returning();
```

Conflict updates use `ON CONFLICT`, for example:

```java
Task saved = tasks.insert(input)
        .onConflictDoUpdate(
                ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()))
        .returning();
```

The driver supports generated-key inserts too. For `ON CONFLICT` inserts,
prefer returned rows when needed; generated-key retrieval cannot be combined
with a conflict clause.

## Connection and feature caveats

The demos use file-backed databases and enable foreign keys on the
`SQLiteDataSource`. SQLite foreign-key enforcement is a per-connection setting;
configure it on the pool or `DataSource`, not once on an unrelated connection.

Drizzql acquires a connection for standalone operations. An ordinary
`jdbc:sqlite::memory:` database is tied to a connection, so the next operation
is not guaranteed to see the schema unless the `DataSource` deliberately keeps
the same database connection. Use a file-backed database or an explicitly
designed shared-memory setup.

SchemaKit treats many SQLite structural changes as table rebuilds. It emits
review items rather than unsafe replacement SQL. See
[Limitations and recovery](../migrations/limitations-and-recovery.md).
