---
layout: docs
title: Insert
description: Build one-row and multi-row INSERT query objects.
permalink: /query-builder/insert/
status: supported
toc: true
---

## Build one row

`Insert` assigns values directly. Unlike repositories, it does not inspect
generated/default metadata or entity properties.

```java
Insert query = Insert.into(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TENANT_ID, "acme")
        .set(Schema.Tasks.PROJECT_ID, 41L)
        .set(Schema.Tasks.ASSIGNEE_ID, null)
        .set(Schema.Tasks.TITLE, "Write docs");

int changed = db.insert(query);
```

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title"
) VALUES (?, ?, ?, ?)
```

Binds: `["acme", 41L, null, "Write docs"]`

Result: `changed = 1`

Typed setters accept either a Java value or an `Expression<T>` of the same
type. A null value remains a bind and retains the column's SQL storage type.

## Build multiple rows

```java
Insert query = Insert.into(Schema.Tasks.TABLE)
        .values(
                Insert.row()
                        .set(Schema.Tasks.TENANT_ID, "acme")
                        .set(Schema.Tasks.PROJECT_ID, 41L)
                        .set(Schema.Tasks.TITLE, "First"),
                Insert.row()
                        .set(Schema.Tasks.TENANT_ID, "acme")
                        .set(Schema.Tasks.PROJECT_ID, 41L)
                        .set(Schema.Tasks.TITLE, "Second"));
```

```sql
INSERT INTO "tasks" ("tenant_id", "project_id", "title")
VALUES (?, ?, ?), (?, ?, ?)
```

Binds: `["acme", 41L, "First", "acme", 41L, "Second"]`

Every row must use the same `Column` instances in the same order. Choose either
`set(...)` for one row or `values(...)`; mixing the two is rejected.

## Choose an output terminal

An `Insert` can be rendered or executed as:

| Need | Query addition | Execution |
|---|---|---|
| affected count | none | `db.insert(query)` |
| PostgreSQL/SQLite rows | `.returning(...)` | `db.insertReturning(...)` |
| one generated key | `.generatedKey(...)` | `db.insertGeneratedKey(...)` |

Returned rows and generated keys are mutually exclusive. Use the
repository insert page for automatic omission of generated/defaulted entity
values, or the conflict DSL for upserts.
