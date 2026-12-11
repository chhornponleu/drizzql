---
layout: default
title: Query data
permalink: /usage/query-data/
---

# Query data

Drizzql builders are immutable: each method returns the next builder state.

## Select

```java
Select tasks = Select.from(Tasks.TASKS)
        .select(Tasks.ID, Tasks.TITLE)
        .where(
                Tasks.STATUS.eq(TaskStatus.OPEN)
                        .and(Tasks.TITLE.like("release%")))
        .orderBy(Tasks.ID.asc())
        .limit(50)
        .offset(0);
```

Supported expression operations include typed equality, inequality,
ordering comparisons, membership, string `like`, and grouping with `and`, `or`,
and `not`. Use `isNull()` or `isNotNull()` for SQL nulls. An empty `in(...)`
renders as a false condition.

Use projections to control a result label:

```java
Select query = Select.from(Tasks.TASKS)
        .select(Tasks.ID.as("taskId"), Tasks.TITLE);
```

Joins are explicit:

```java
Select query = Select.from(Tasks.TASKS)
        .innerJoin(Users.USERS, Tasks.ASSIGNEE_ID.eq(Users.ID))
        .select(Tasks.ID, Tasks.TITLE, Users.NAME.as("assigneeName"));
```

Pagination is rendered at execution time. Offset requires a limit.

## Read rows

Typed expression lookup preserves projection identity:

```java
List<String> titles = db.select(query, (row, rowNumber) ->
        row.get(Tasks.TITLE));
```

Label lookup is useful for explicitly mapped projections:

```java
String title = row.get("title", String.class);
```

Duplicate labels are rejected by the record mapper because component binding
would be ambiguous.

## Map records

The `Class<T>` select overload maps result labels to record component names.
Column order
does not need to match record order:

```java
record TaskRow(long id, String title) {}

List<TaskRow> rows = db.select(
        Select.from(Tasks.TASKS)
                .select(Tasks.TITLE)
                .select(Tasks.ID),
        TaskRow.class);
```

Use `Records.mapper(TaskRow.class)` when a method explicitly accepts only a
`RowMapper`, or reuse a mapper in a shared helper.

Use aliases when the record component name differs from the column label:

```java
Tasks.TENANT_ID.as("tenantId")
```

Missing components, duplicate labels, and SQL `NULL` assigned to a primitive
component produce a `MappingException`. Record discovery and projection-shape
bindings are cached.

## Insert

```java
int inserted = db.insert(
        Insert.into(Tasks.TASKS)
                .set(Tasks.ID, 1L)
                .set(Tasks.TITLE, "Task"));
```

PostgreSQL and SQLite can return rows:

```java
List<TaskRow> created = db.insertReturning(
        Insert.into(Tasks.TASKS)
                .set(Tasks.TITLE, "Task")
                .returning(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

To return one generated identifier without a follow-up select:

```java
long id = db.insertReturning(
        Insert.into(Tasks.TASKS)
                .set(Tasks.TITLE, "Task")
                .returning(Tasks.ID),
        Tasks.ID);
```

This is the concise `RETURNING` form on PostgreSQL and SQLite. It is rejected
at render time on MySQL 8.4.

MySQL 8.4 uses the separate single-insert generated-key path:

```java
long id = db.insertGeneratedKey(
        Insert.into(Tasks.TASKS)
                .set(Tasks.TITLE, "Task")
                .generatedKey(Tasks.ID),
        Tasks.ID);
```

Generated-key retrieval is deliberate; do not combine it with returned
columns. Dialect support is checked before JDBC is called.

## Update and delete

Updates and deletes require an explicit `where(...)` condition:

```java
int changed = db.update(
        Update.table(Tasks.TASKS)
                .set(Tasks.TITLE, "Done")
                .where(Tasks.ID.eq(1L)));

int deleted = db.delete(
        Delete.from(Tasks.TASKS)
                .where(Tasks.ID.eq(1L)));
```

Assignments retain column types at compile time. Assigning a `String` to a
numeric column does not compile.

## Render only

Every builder exposes `render(Dialect)`:

```java
RenderedQuery rendered = tasks.render(Dialects.POSTGRESQL);
```

Use this for diagnostics, snapshots, and capability validation without
executing a statement.

Next: [relations](relations.md) or [database connections](database-connections.md).
