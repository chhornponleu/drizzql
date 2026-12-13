---
layout: docs
title: Update
description: Build guarded, typed UPDATE query objects.
permalink: /query-builder/update/
status: supported
toc: true
---

## Require an explicit predicate

Every `Update` needs at least one assignment and one `where(...)` condition.

```java
Update query = Update.table(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TITLE, "Revised")
        .where(
                Schema.Tasks.TENANT_ID.eq("acme")
                        .and(Schema.Tasks.ID.eq(12L)));

int changed = db.update(query);
```

```sql
UPDATE "tasks"
SET "title" = ?
WHERE ("tasks"."tenant_id" = ? AND "tasks"."id" = ?)
```

Binds: `["Revised", "acme", 12L]`

Result: `changed = 1`, or `0` for no matching row.

Rendering an update without an assignment or condition throws
`IllegalStateException`. There is no update-all shortcut.

## Assign values or expressions

The assignment type comes from the selected column:

```java
Update.table(Schema.Tasks.TABLE)
        .set(Schema.Tasks.ASSIGNEE_ID, 3L)
        .where(Schema.Tasks.ID.eq(12L));
```

A value of the wrong Java type is rejected at compile time. An `Expression<T>`
can also be assigned when the expression is bound to the same table:

```java
Update.table(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TITLE, Schema.Tasks.TITLE)
        .where(Schema.Tasks.ID.eq(12L));
```

That form is type safe, although assigning a column to itself is normally a
no-op. The conflict DSL provides the separate `excluded()` expression for
inserted values.

## Return rows or batch

On PostgreSQL and SQLite:

```java
List<TaskRow> rows = db.updateReturning(
        query.returning(
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.ID,
                Schema.Tasks.TITLE),
        (row, rowNumber) -> new TaskRow(
                row.get(Schema.Tasks.TENANT_ID),
                row.get(Schema.Tasks.ID),
                row.get(Schema.Tasks.TITLE)));
```

Use `db.updateBatch(...)` for an ordered collection of distinct update query
objects. Batch updates cannot request returned rows.
