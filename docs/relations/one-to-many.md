---
layout: docs
title: One-to-many
description: Batch project-to-task loading by a full tenant-scoped key.
permalink: /relations/one-to-many/
status: supported
toc: true
---

## Define the edge

The source key is the parent primary key. The target key is the child's
matching foreign key:

```java
public static final Relationship TASKS =
        Relationship.oneToMany(
                Schema.Projects.KEY,
                Schema.Tasks.PROJECT_KEY);

public static final RepositoryRelation<Project, Task> PROJECT_TASKS =
        RepositoryRelation.of(
                Project.class,
                TASKS,
                Task.class)
                .select(
                        Schema.Tasks.TENANT_ID,
                        Schema.Tasks.ID,
                        Schema.Tasks.PROJECT_ID,
                        Schema.Tasks.ASSIGNEE_ID,
                        Schema.Tasks.TITLE)
                .orderBy(Schema.Tasks.ID.asc());
```

## Fetch and read children

```java
RelationResult<Project> graph = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .orderBy(Schema.Projects.ID.asc())
        .with(PROJECT_TASKS)
        .fetch();

Project project = graph.roots().getFirst();
List<Task> tasks = graph.related(PROJECT_TASKS, project);
```

For two root project keys, the relation executes one child lookup similar to:

```sql
SELECT "tasks"."tenant_id", "tasks"."id",
       "tasks"."project_id", "tasks"."assignee_id", "tasks"."title"
FROM "tasks"
WHERE (("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
    OR ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?))
ORDER BY "tasks"."id" ASC
```

Binds: `["acme", 1L, "acme", 2L]`

Result for the first project: `List<Task>` containing only rows whose
composite key is `("acme", 1L)`.

`related(...)` returns an immutable empty list when a parent has no children.
The loader batches the distinct root keys; it never runs one select per
project.

## Keep identity tenant-safe

Do not reduce `PROJECT_KEY` to project id when ids are reused across tenants.
The source and target full key are both extracted and grouped, so projects
`("acme", 1)` and `("beta", 1)` cannot exchange tasks.
