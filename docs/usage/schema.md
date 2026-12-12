---
layout: default
title: Schema
permalink: /usage/schema/
---

# Schema

Schema declarations are ordinary Java classes. They describe physical tables
and expose typed references. Entity mapping and CRUD belong in
[repositories](repository.md).

## Columns

```java
public final class Tasks extends Table {
    public static final Tasks TABLE = new Tasks();
    public static final ComparableColumn<Long> ID = TABLE.id;
    public static final StringColumn TITLE = TABLE.title;
    public static final Column<TaskStatus> STATUS = TABLE.status;
    public static final Column<Instant> CREATED_AT = TABLE.createdAt;
    public static final Key PRIMARY_KEY = TABLE.key;

    private final ComparableColumn<Long> id;
    private final StringColumn title;
    private final Column<TaskStatus> status;
    private final Column<Instant> createdAt;
    private final Key key;

    private Tasks() {
        super("tasks");
        id = generatedBigintColumn("id");
        title = varcharColumn("title", false);
        status = enumColumn("status", TaskStatus.class, false);
        createdAt = defaultedTimestampColumn("created_at");
        key = primaryKey(id);
    }
}
```

The boolean passed to a normal declaration is nullability. SQL absence is
tested explicitly with `isNull()` and `isNotNull()`.

Every column retains:

- its exact table reference;
- Java type and `SqlType`;
- column name and nullability;
- whether it is identity-generated;
- whether the database supplies a default.

Use the generated/default helpers, or `markGenerated(column)` and
`markDefaulted(column)` for another column type. Generated values are omitted
from repository inserts unless the caller explicitly includes one.

## Keys and relationships

`primaryKey(...)` stores the table's ordered physical key:

```java
key = primaryKey(tenantId, id);
```

Additional ordered relationship keys use `Key.of(...)`:

```java
Key taskKey = Key.of(Tasks.TENANT_ID, Tasks.ID);
Key projectKey = Key.of(Tasks.TENANT_ID, Tasks.PROJECT_ID);
```

Schema may declare the relationship's key/cardinality shape:

```java
public static final Relationship TASKS =
        Relationship.oneToMany(Projects.PRIMARY_KEY, Tasks.PROJECT_KEY);
```

Schema does not contain child projections, ordering, mapping, or service
filters. Those choices belong to `RepositoryRelation`; see
[relations](relations.md).

Foreign keys retain matching arity:

```java
ForeignKey tasksProject =
        new ForeignKey(Tasks.PROJECT_KEY, Projects.PRIMARY_KEY);
```

## Aliases

`Table.as(...)` creates a distinct table identity. Rebind columns before using
them:

```java
Table assigned = Tasks.TABLE.as("assigned_task");
Column<Long> assignedId = assigned.column(Tasks.ID);

Select query = Select.from(Tasks.TABLE)
        .innerJoin(assigned, Tasks.ID.eq(assignedId))
        .select(Tasks.ID, assignedId);
```

Aliases retain generated/default and primary-key metadata, but repositories are
bound to original tables rather than aliases.

## Dialect model

Choose one dialect for the executor:

- `Dialects.POSTGRESQL`
- `Dialects.MYSQL_84`
- `Dialects.SQLITE`

Dialect capabilities cover identifier quoting, pagination, returned rows,
generated keys, bind limits, and conflict syntax. Unsupported requests fail
during rendering, before a write executes.

Next: [repository](repository.md) or [query data](query-data.md).
