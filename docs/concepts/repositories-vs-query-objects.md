---
layout: docs
title: Repositories vs query objects
description: Decide when to use mapped entity repositories and when to execute immutable query objects directly.
permalink: /concepts/repositories-vs-query-objects/
status: supported
toc: true
---

Repositories and query objects are two entry points to the same `Select`,
`Insert`, `Update`, and `Delete` renderers. Choose based on ownership and
mapping, not on a performance tier.

## Use a repository for an entity

A concrete repository binds one Java entity type to one original table:

```java
public final class ProjectRepository
        extends DrizzqlRepository<ProjectGraph.Project> {
    public ProjectRepository(Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}
```

The repository selects all mapped columns by default and maps a row into the
record:

```java
Optional<ProjectGraph.Project> project =
        projects.findByKey("acme", 42L);

List<ProjectGraph.Project> page = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .orderBy(Schema.Projects.ID.asc())
        .limit(20)
        .list();
```

Repositories provide:

- single and multiple-row inserts;
- generated/default-aware entity inserts;
- entity-key and condition-based updates and deletes;
- batches;
- explicit relationships through `RepositoryRelation`;
- `using(tx)` sessions for a shared transaction.

They do not derive finder methods from interface names and do not create
proxies. They also do not track changes. An `update(entity)` is an explicit
statement assembled from the entity's current values and primary key.

## Use a query object for a statement

Direct objects are useful when a statement has a custom projection, must be
rendered before execution, or should not be presented as entity ownership:

```java
public record TaskSummary(long id, String title) {
}

Select query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .andWhere(Schema.Tasks.PROJECT_ID.eq(42L));

List<TaskSummary> summaries = db.select(query, TaskSummary.class);
RenderedQuery diagnostic = query.render(Dialects.POSTGRESQL);
```

`Records.mapper` matches result labels `id` and `title` to the record
components. Use `as("taskId")` and a matching Java name when the labels differ.

You can also obtain a custom row projection through a repository:

```java
List<TaskSummary> summaries = tasks.select()
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .list(TaskSummary.class);
```

That form is still repository-owned and inherits the repository's execution
boundary and table binding.

## Joins and relationships

Use an explicit query or repository join when the result is one flat row shape:

```java
Table taskTable = Schema.Tasks.TABLE.as("candidate");
Column<String> candidateTenant =
        taskTable.column(Schema.Tasks.TENANT_ID);
Column<Long> candidateProjectId =
        taskTable.column(Schema.Tasks.PROJECT_ID);

Select sameProject = Select.from(Schema.Tasks.TABLE)
        .innerJoin(
                taskTable,
                Schema.Tasks.TENANT_ID.eq(candidateTenant)
                        .and(Schema.Tasks.PROJECT_ID.eq(candidateProjectId)))
        .select(Schema.Tasks.ID, taskTable.column(Schema.Tasks.ID));
```

Use a `RepositoryRelation` when application code needs separate root and
related entities. The relation loader preserves the graph and batches child
lookups, avoiding the one-row-per-related-row expansion of a flat join.

## Unsupported abstractions

Neither API exposes raw SQL fragments, grouping, aggregation, window
functions, CTEs, unions, or interface repositories. If a statement needs those
features, use a separate JDBC integration rather than making Drizzql's entity
repository pretend to own it.

Neither API maintains a persistence context, automatic dirty checking, lazy
entities, or an identity map.

Next: start the schema reference with
[Tables and columns](../schema/tables-and-columns.md).

