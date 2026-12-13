---
layout: docs
title: Upsert and conflicts
description: Use dialect-specific conflict actions from repository inserts.
permalink: /repositories/upsert-and-conflicts/
status: supported
toc: true
---

## PostgreSQL and SQLite

Use `onConflictDoUpdate` with an explicit unique target. The `excluded()`
expression reads the value from the row proposed by the insert.

```java
Task saved = tasks.insert(new Task(
                "acme", 41L, 7L, null, "Incoming"))
        .includeGenerated(Schema.Tasks.ID)
        .onConflictDoUpdate(
                ConflictUpdate.target(Schema.Tasks.KEY)
                        .set(Schema.Tasks.PROJECT_ID,
                                Schema.Tasks.PROJECT_ID.excluded())
                        .set(Schema.Tasks.TITLE,
                                Schema.Tasks.TITLE.excluded()))
        .returning();
```

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title", "id"
) VALUES (?, ?, ?, ?, ?)
ON CONFLICT ("tenant_id", "id") DO UPDATE
SET "project_id" = excluded."project_id",
    "title" = excluded."title"
RETURNING "tenant_id", "id", "project_id", "assignee_id", "title"
```

Binds: `["acme", 7L, null, "Incoming", 41L]`

Result: the inserted or updated `Task`.

`includeGenerated(...)` is opt-in and requires a non-null entity value. Normal
repository inserts always omit generated columns, regardless of the Java value.
It is available on `insert(...)`, not on `insertAll(...)`.

Ignore a matching key with:

```java
int changed = tasks.insert(incoming)
        .includeGenerated(Schema.Tasks.ID)
        .onConflictDoNothing(Schema.Tasks.KEY)
        .execute();
```

The `ConflictUpdate` builder may also set literals and add an `ON CONFLICT
DO UPDATE` `where(...)` condition on dialects that accept it.

`insertAll(...)` exposes the same conflict actions, but its generated columns
remain omitted and every inserted row must use the same included columns.

## MySQL 8.4

MySQL chooses an action from any duplicate key and does not accept a conflict
target:

```java
int changed = tasks.insert(new Task(
                "acme", 41L, 7L, null, "Incoming"))
        .includeGenerated(Schema.Tasks.ID)
        .onDuplicateKeyUpdate(
                ConflictUpdate.any()
                        .set(Schema.Tasks.TITLE,
                                Schema.Tasks.TITLE.excluded()))
        .execute();
```

```sql
INSERT INTO `tasks` (
  `tenant_id`, `project_id`, `assignee_id`, `title`, `id`
) VALUES (?, ?, ?, ?, ?)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`)
```

MySQL conflict updates do not support a selected target, a conflict `WHERE`
clause, returned rows, or generated-key retrieval. Use a supported terminal
for the chosen dialect; capability errors are raised before JDBC executes.
