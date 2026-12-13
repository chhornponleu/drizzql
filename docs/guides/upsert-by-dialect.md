---
layout: docs
title: Upsert by dialect
description: Write conflict updates for PostgreSQL, SQLite, and MySQL 8.4 using Drizzql's actual conflict builders.
permalink: /guides/upsert-by-dialect/
status: supported
toc: true
---

Choose the conflict builder from the selected dialect. The same fluent method
is not portable between `ON CONFLICT` and `ON DUPLICATE KEY UPDATE`.

## PostgreSQL

PostgreSQL requires an explicit update target:

```java
Task saved = tasks.insert(input)
        .onConflictDoUpdate(
                ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()))
        .returning();
```

The generated form is:

```sql
ON CONFLICT ("id") DO UPDATE
SET "title" = excluded."title"
```

The conflict target can be constructed from a `Key`:
`ConflictUpdate.target(Tasks.KEY)`. An additional `where(...)` can guard
the update.

## SQLite

SQLite also uses `ON CONFLICT`, and supports the same explicit-target form:

```java
Task saved = tasks.insert(input)
        .onConflictDoUpdate(
                ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()))
        .returning();
```

`ConflictUpdate.any()` is represented without a target in the current SQLite
dialect model. Use an explicit target when the SQL and expected conflict
behavior are important to the migration and database version.

## MySQL 8.4

Use the MySQL-specific builder and no target:

```java
int changed = tasks.insert(input)
        .onDuplicateKeyUpdate(
                ConflictUpdate.any()
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()))
        .execute();
```

The generated SQL uses ``ON DUPLICATE KEY UPDATE `title` =
VALUES(`title`)`` with MySQL identifier quoting. A successful insert/update count
can be `1` or `2`.

MySQL rejects these combinations in Drizzql:

- `ConflictUpdate.target(...)`;
- a conflict update `where(...)`;
- `onConflictDoUpdate(...)`;
- `onConflictDoNothing(...)`; and
- generated-key retrieval combined with a conflict clause.

MySQL does not support `returning()`. Follow an upsert with a key-based read when
the application needs the resulting row.

## Do nothing

PostgreSQL and SQLite support:

```java
int changed = tasks.insert(input)
        .onConflictDoNothing(Tasks.ID)
        .execute();
```

When a returned-row terminal is used, a skipped conflict produces no row and
the repository's single-row `returning()` terminal reports the mismatch rather
than issuing a select.

For multiple rows, `insertAll(...)` accepts the same conflict methods, but
generated-key terminals are not available for multi-row inserts.

