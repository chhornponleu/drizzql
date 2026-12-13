---
layout: docs
title: Batches
description: Choose multi-row inserts or ordered JDBC batches for repositories.
permalink: /repositories/batches/
status: supported
toc: true
---

## One multi-row insert

`insertAll(...)` renders one `INSERT` with several value tuples.

```java
List<Task> created = tasks.insertAll(List.of(
                new Task("acme", 0L, 41L, null, "First"),
                new Task("acme", 0L, 41L, 3L, "Second")))
        .returning();
```

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title"
) VALUES (?, ?, ?, ?), (?, ?, ?, ?)
RETURNING "tenant_id", "id", "project_id", "assignee_id", "title"
```

Binds: `["acme", 41L, null, "First", "acme", 41L, 3L, "Second"]`

All rows must contain the same included columns in the same order. A null
defaulted value can cause one row to omit that column while another row
includes it; such shapes cannot share one `insertAll` statement. Use a JDBC
batch instead.

On MySQL, `insertAll(...).execute()` is available but `returning()` is not.

## Ordered JDBC batches

`insertBatch(...)` builds one insert per entity, preserving generated/default
omission independently:

```java
int[] inserted = tasks.insertBatch(
        new Task("acme", 0L, 41L, null, "Third"),
        new Task("acme", 0L, 41L, 3L, "Fourth"))
        .execute();
```

Result: `[1, 1]` for an ordinary one-row-per-entity driver response.

`updateBatch(...)` accepts complete entities and creates guarded, key-based
updates:

```java
int[] updated = tasks.updateBatch(revisedOne, revisedTwo).execute();
```

The driver result array remains in input order. Consecutive queries with the
same SQL and bind types share a prepared-statement batch; different shapes form
different groups.

| Operation | Statements | Terminal |
|---|---:|---|
| `insertAll` | One multi-value statement | `execute()` or `returning()` |
| `insertBatch` | One or more JDBC batch statements | `execute()` |
| `updateBatch` | One or more JDBC batch statements | `execute()` |

Repository batches reject an empty input list. Returned rows and generated-key
requests are unavailable for JDBC batches.

## Atomicity is explicit

Batches are not implicit transactions. Use `db.transaction(...)` and scoped
repositories when every update must commit or roll back together.
