---
layout: default
title: Schema
permalink: /usage/schema/
---

# Schema

Schema declarations are ordinary Java classes. Drizzql uses their generic
signatures at compile time and their table, key, and storage metadata at run
time.

## Columns

Extend `Table` and create columns in the constructor:

```java
public final class Tasks extends Table {
    public static final Tasks TASKS = new Tasks();
    public static final ComparableColumn<Long> ID = TASKS.id;
    public static final StringColumn TITLE = TASKS.title;
    public static final Column<TaskStatus> STATUS = TASKS.status;
    public static final Column<Instant> CREATED_AT = TASKS.createdAt;

    private final ComparableColumn<Long> id;
    private final StringColumn title;
    private final Column<TaskStatus> status;
    private final Column<Instant> createdAt;

    private Tasks() {
        super("tasks");
        id = bigintColumn("id", false);
        title = varcharColumn("title", false);
        status = enumColumn("status", TaskStatus.class, false);
        createdAt = timestampColumn("created_at", false);
    }
}
```

The boolean passed to a column declaration is its nullability. A nullable
column still has a typed Java value; SQL absence is represented separately
with `isNull()` and `isNotNull()`.

Available helpers include booleans, small/regular/big integers, varchar,
timestamps, UUIDs, JSONB strings, and enums. A column carries:

- its exact `Table` reference;
- its Java type;
- its `SqlType`;
- its column name;
- its nullability.

## Keys

Use ordered `Key` values for primary, unique, and relationship keys:

```java
Key projectKey = Key.of(Tasks.TENANT_ID, Tasks.ID);
```

Order matters for composite binds and relationship grouping. A `Key` requires
all columns to belong to the same table reference.

Typed relationship descriptors can live in these same schema classes; see
[relations](relations.md) for lazy declarations and nested `with` queries.

Declare a foreign key with matching source and target arity:

```java
ForeignKey tasksProject = new ForeignKey(
        Tasks.PROJECT_KEY,
        Projects.PRIMARY_KEY);
```

## Aliases

`Table.as(...)` creates a distinct table reference. Rebind original columns to
the alias before using them:

```java
Table assigned = Tasks.TASKS.as("assigned_task");
Column<Long> assignedId = assigned.column(Tasks.ID);

Select query = Select.from(Tasks.TASKS)
        .innerJoin(
                assigned,
                Tasks.ID.eq(assignedId))
        .select(Tasks.ID, assignedId);
```

Using an unbound alias column is rejected while rendering the query rather
than reaching JDBC.

## Dialect model

Choose one renderer/executor dialect from `Dialects`:

- `Dialects.POSTGRESQL`
- `Dialects.MYSQL_84`
- `Dialects.SQLITE`

Dialect capabilities control identifier quoting, pagination, returned rows,
generated-key behavior, and bind limits. Unsupported requests fail during
rendering, before a write executes.

Next: [query data](query-data.md) or [relations](relations.md).
