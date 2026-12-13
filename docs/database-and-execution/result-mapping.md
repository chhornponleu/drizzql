---
layout: docs
title: Result mapping
description: Map JDBC rows to records, repository-backed JavaBeans, scalar values, or custom RowMapper implementations.
permalink: /database-and-execution/result-mapping/
status: supported
toc: true
---

Drizzql maps a typed result shape to a `Row`, then creates values with a
repository model, a record mapper, or a custom `RowMapper<T>`.

## Record mapping

Passing a class to a direct select uses `Records.mapper(Class<T>)`. That class
must be a record:

```java
record TaskRow(long id, String title) {}

List<TaskRow> rows = db.select(
        Select.from(Tasks.TABLE)
                .select(Tasks.ID, Tasks.TITLE),
        TaskRow.class);
```

Record components are matched to JDBC result labels, so use `Column.as(...)`
when a label must differ:

```java
record TaskView(String name, long value) {}

List<TaskView> rows = db.select(
        Select.from(Tasks.TABLE)
                .select(
                        Tasks.TITLE.as("name"),
                        Tasks.ID.as("value")),
        TaskView.class);
```

Record mapping has these rules:

- projection order may differ from canonical component order;
- every component label must be present;
- duplicate labels are rejected;
- labels are matched exactly to record component names;
- a SQL `NULL` cannot map to a primitive component; and
- the canonical record constructor is invoked.

Records are the only class form accepted by `Records.mapper(...)`; direct class
mapping is not a generic JavaBean mapper.

## Repository records and JavaBeans

`DrizzqlRepository<T>` supports both records and JavaBeans. Repository mapping
uses column names and entity properties:

```java
record Task(long id, String title) {}
```

Underscores are removed and names are compared case-insensitively:
`created_at` maps to `createdAt`.

A JavaBean must have:

- a no-argument constructor, including a non-public accessible constructor;
- readable getters for its properties;
- setters for mapped properties; and
- exact property types matching the associated columns.

Primitive properties cannot receive SQL `NULL`. Use wrapper types for nullable
columns.

Every table column must match one entity property, and every unmapped entity
property must be ignored or explicitly mapped:

```java
RepositoryMapping<TaskBean> mapping =
        RepositoryMapping.of(TaskBean.class, Tasks.TABLE)
                .column("displayName", Tasks.TITLE)
                .ignore("transientNote");

final class TaskRepository extends DrizzqlRepository<TaskBean> {
    TaskRepository(Drizzql db, RepositoryMapping<TaskBean> mapping) {
        super(db, mapping);
    }
}

TaskRepository tasks = new TaskRepository(db, mapping);
```

The repository constructor accepting `RepositoryMapping<T>` is the actual
customization point. Mark generated/defaulted columns in the `Table` definition,
or on the mapping, so inserts and updates use the intended roles.

## Custom row mapping

Use `RowMapper<T>` for scalar values, views, or mapping logic that should not
be a record:

```java
List<String> titles = db.select(
        Select.from(Tasks.TABLE).select(Tasks.TITLE),
        (row, rowNumber) -> row.get(Tasks.TITLE));
```

`row.get(column)` uses projection identity and the selected column's codec.
`row.get(label, type)` uses a result label and requires an exact Java type.
`valueAt(index)` is positional. The `rowNumber` argument starts at zero.

The method may declare `SQLException`. A mapper failure propagates as a runtime
mapping failure or a `DataAccessException`, and Drizzql still closes the
`ResultSet`, statement, and connection.

## Projection shape is explicit

`Row` verifies that the number of JDBC result columns equals the number of
query projections. It builds codec readers from the query expression's Java
type and the column's `SqlType`.

Do not assume arbitrary SQL columns or lazy ORM associations can be materialized.
For extra projections, use a purpose-built record or `RowMapper`. For
relations, use `RepositoryRelation` and `RelationResult` rather than trying to
hydrate nested graphs in one flat mapper.
