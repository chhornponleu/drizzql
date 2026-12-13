---
layout: docs
title: Returning and generated keys
description: Read mutation results with RETURNING or JDBC generated keys.
permalink: /query-builder/returning-and-generated-keys/
status: supported
toc: true
---

## PostgreSQL and SQLite: RETURNING

Add returned columns to the query, then choose the matching execution method.

```java
Insert insert = Insert.into(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TENANT_ID, "acme")
        .set(Schema.Tasks.PROJECT_ID, 41L)
        .set(Schema.Tasks.TITLE, "Write docs")
        .returning(
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.ID,
                Schema.Tasks.PROJECT_ID,
                Schema.Tasks.TITLE);

List<TaskRow> created = db.insertReturning(
        insert,
        (row, rowNumber) -> new TaskRow(
                row.get(Schema.Tasks.TENANT_ID),
                row.get(Schema.Tasks.ID),
                row.get(Schema.Tasks.TITLE)));
```

```sql
INSERT INTO "tasks" ("tenant_id", "project_id", "title")
VALUES (?, ?, ?)
RETURNING "tenant_id", "id", "project_id", "title"
```

Binds: `["acme", 41L, "Write docs"]`

Result: `List<TaskRow>`; the terminal can support one or several inserted rows.

Update and delete use `db.updateReturning(...)` and `db.deleteReturning(...)`.
Their result lists have one entry per affected row returned by the database.

For a single returned column, insert also supports the typed convenience:

```java
long id = db.insertReturning(insert, Schema.Tasks.ID);
```

That convenience requires exactly one returned row.

## MySQL 8.4: generated key

MySQL 8.4 has no mutation `RETURNING`. For a single insert, request JDBC key
metadata:

```java
Insert insert = Insert.into(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TENANT_ID, "acme")
        .set(Schema.Tasks.PROJECT_ID, 41L)
        .set(Schema.Tasks.TITLE, "Write docs")
        .generatedKey(Schema.Tasks.ID);

long id = db.insertGeneratedKey(insert, Schema.Tasks.ID);
```

```sql
INSERT INTO `tasks` (`tenant_id`, `project_id`, `title`)
VALUES (?, ?, ?)
```

Result: `id = 100`

## Terminal restrictions

A generated-key request supports one inserted row and one key column. It
cannot be combined with returned columns or a conflict action. Batches cannot
return rows or keys.

Unsupported dialect features throw before the mutation reaches JDBC. For a
portable MySQL/PostgreSQL/SQLite code path, treat "count only" as the common
case and branch output handling by configured dialect.
