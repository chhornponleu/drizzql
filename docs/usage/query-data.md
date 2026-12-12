---
layout: default
title: Query data
permalink: /usage/query-data/
---

# Query data

Use [repositories](repository.md) for ordinary entity CRUD. The query-object
API remains available for rendering, reusable statements, custom projections,
aggregates, diagnostics, and framework integrations.

Every builder is immutable: a method returns the next query state.

## Select

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID, Tasks.TITLE)
        .where(
                Tasks.STATUS.eq(TaskStatus.OPEN)
                        .and(Tasks.TITLE.like("release%")))
        .orderBy(Tasks.ID.asc())
        .limit(50)
        .offset(0);

List<TaskRow> rows = db.select(query, TaskRow.class);
```

Conditions include typed equality, ordering comparisons, membership, string
`like`, grouping, and `not`. SQL nulls use `isNull()`/`isNotNull()`. An empty
`in(...)` renders as a false condition.

Projection aliases control result labels:

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID.as("taskId"), Tasks.TITLE);
```

Joins remain explicit:

```java
Select query = Select.from(Tasks.TABLE)
        .innerJoin(Users.TABLE, Tasks.ASSIGNEE_ID.eq(Users.ID))
        .select(
                Tasks.ID,
                Tasks.TITLE,
                Users.NAME.as("assigneeName"));
```

## Rows and records

Typed lookup preserves expression identity:

```java
List<String> titles = db.select(query, (row, rowNumber) ->
        row.get(Tasks.TITLE));
```

The record mapper binds result labels to record component names and caches the
binding per projection shape:

```java
record TaskRow(long id, String title) {
}

List<TaskRow> rows = db.select(
        Select.from(Tasks.TABLE)
                .select(Tasks.TITLE)
                .select(Tasks.ID),
        TaskRow.class);
```

Use aliases when Java and SQL names differ:

```java
Tasks.TENANT_ID.as("tenantId")
```

Duplicate labels, missing components, and SQL `NULL` mapped to a primitive fail
with `MappingException`.

## Insert

```java
int inserted = db.insert(
        Insert.into(Tasks.TABLE)
                .set(Tasks.ID, 1L)
                .set(Tasks.TITLE, "Task"));
```

PostgreSQL and SQLite returned rows:

```java
List<TaskRow> created = db.insertReturning(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, "Task")
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

Return one column:

```java
long id = db.insertReturning(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, "Task")
                .returning(Tasks.ID),
        Tasks.ID);
```

MySQL 8.4 uses Connector/J generated keys:

```java
long id = db.insertGeneratedKey(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, "Task")
                .generatedKey(Tasks.ID),
        Tasks.ID);
```

### Multiple rows

```java
List<TaskRow> created = db.insertReturning(
        Insert.into(Tasks.TABLE)
                .values(
                        Insert.row()
                                .set(Tasks.ID, 1L)
                                .set(Tasks.TITLE, "One"),
                        Insert.row()
                                .set(Tasks.ID, 2L)
                                .set(Tasks.TITLE, "Two"))
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

All rows must use the same columns in the same order. Generated-key retrieval
remains single-row only.

### Conflicts

```java
List<TaskRow> saved = db.insertReturning(
        Insert.into(Tasks.TABLE)
                .set(Tasks.ID, taskId)
                .set(Tasks.TITLE, incomingTitle)
                .onConflictDoUpdate(
                        ConflictUpdate.target(Tasks.ID)
                                .set(Tasks.TITLE, Tasks.TITLE.excluded()))
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

PostgreSQL/SQLite use `onConflict...`; MySQL 8.4 uses:

```java
int changed = db.insert(
        Insert.into(Tasks.TABLE)
                .set(Tasks.ID, taskId)
                .set(Tasks.TITLE, incomingTitle)
                .onDuplicateKeyUpdate(
                        ConflictUpdate.any()
                                .set(Tasks.TITLE, Tasks.TITLE.excluded())));
```

Capability validation rejects the wrong form before JDBC.

### JDBC batches

```java
int[] counts = db.insertBatch(
        Insert.into(Tasks.TABLE)
                .set(Tasks.ID, 1L)
                .set(Tasks.TITLE, "One"),
        Insert.into(Tasks.TABLE)
                .set(Tasks.ID, 2L)
                .set(Tasks.TITLE, "Two"));
```

Compatible consecutive SQL shapes share a prepared statement. Input order and
count order are preserved. Batches reject returned rows and generated-key
requests before execution. Use a transaction for all-or-nothing behavior.

## Update

Every update requires `where(...)`:

```java
int changed = db.update(
        Update.table(Tasks.TABLE)
                .set(Tasks.TITLE, "Done")
                .where(Tasks.ID.eq(1L)));
```

PostgreSQL and SQLite can return the updated rows:

```java
List<TaskRow> rows = db.updateReturning(
        Update.table(Tasks.TABLE)
                .set(Tasks.TITLE, "Done")
                .where(Tasks.ID.eq(1L))
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

Typed assignments reject a `String` assignment to a numeric column at compile
time.

Batch different updates:

```java
int[] changed = db.updateBatch(
        Update.table(Tasks.TABLE)
                .set(Tasks.TITLE, "One")
                .where(Tasks.ID.eq(1L)),
        Update.table(Tasks.TABLE)
                .set(Tasks.TITLE, "Two")
                .where(Tasks.ID.eq(2L)));
```

For a uniform update, use one `IN` condition instead of a batch.

## Delete

```java
int deleted = db.delete(
        Delete.from(Tasks.TABLE)
                .where(Tasks.ID.eq(1L)));
```

Returned deletes:

```java
List<TaskRow> deleted = db.deleteReturning(
        Delete.from(Tasks.TABLE)
                .where(Tasks.ID.eq(1L))
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

There is no table-first `db.delete(table)` form. Entity CRUD and safe guarded
builders belong to [repositories](repository.md).

## Render only

```java
RenderedQuery rendered = query.render(Dialects.POSTGRESQL);
```

`render(...)` is also where unsupported dialect operations are rejected before
execution.

Next: [relations](relations.md) or [database connections](database-connections.md).
