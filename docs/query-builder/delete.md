---
layout: docs
title: Delete
description: Build guarded DELETE query objects and optional returned rows.
permalink: /query-builder/delete/
status: supported
toc: true
---

## Build a delete

`Delete.from(...)` renders only with an explicit condition.

```java
Delete query = Delete.from(Schema.Tasks.TABLE)
        .where(
                Schema.Tasks.TENANT_ID.eq("acme")
                        .and(Schema.Tasks.ID.eq(12L)));

int changed = db.delete(query);
```

```sql
DELETE FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."id" = ?)
```

Binds: `["acme", 12L]`

Result: `changed = 1`.

There is no table-first shorthand and no delete-all terminal in the query
objects. Omitting `where(...)` raises `IllegalStateException` while rendering,
before JDBC executes.

## Return removed rows

PostgreSQL and SQLite support `DELETE ... RETURNING`:

```java
Delete returning = Delete.from(Schema.Tasks.TABLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .returning(
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.ID,
                Schema.Tasks.TITLE);

List<TaskRow> removed =
        db.deleteReturning(returning, (row, rowNumber) -> new TaskRow(
                row.get(Schema.Tasks.TENANT_ID),
                row.get(Schema.Tasks.ID),
                row.get(Schema.Tasks.TITLE)));
```

Result: all removed task projections, in the database driver's returned order.
Specify an insert/update/delete `RETURNING` operation explicitly; calling
`db.delete(...)` on a query with returned columns is rejected.

MySQL 8.4 supports only the affected-row terminal. The core API does not expose
a DELETE batch operation; execute multiple guarded deletes in a transaction if
they must be atomic.
