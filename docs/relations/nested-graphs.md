---
layout: docs
title: Nested graphs
description: Request batched nested and sibling relation edges.
permalink: /relations/nested-graphs/
status: supported
toc: true
---

## Configure a nested descriptor

Build the deepest edge first, then attach it to its child owner:

```java
public static final RepositoryRelation<Task, User> ASSIGNEE =
        RepositoryRelation.of(
                Task.class,
                Schema.Tasks.ASSIGNEE,
                User.class);

public static final RepositoryRelation<Project, Task> TASKS =
        RepositoryRelation.of(
                Project.class,
                Schema.Projects.TASKS,
                Task.class)
                .select(
                        Schema.Tasks.TENANT_ID,
                        Schema.Tasks.ID,
                        Schema.Tasks.PROJECT_ID,
                        Schema.Tasks.ASSIGNEE_ID,
                        Schema.Tasks.TITLE)
                .orderBy(Schema.Tasks.ID.asc())
                .with(ASSIGNEE);
```

The parent `TASKS` relation and nested `ASSIGNEE` relation remain independent
descriptors. A sibling edge can be attached to the root:

```java
public static final RepositoryRelation<Project, User> MEMBERS =
        RepositoryRelation.of(
                Project.class,
                Schema.Projects.MEMBERS,
                User.class);
```

## Fetch one explicit graph

```java
RelationResult<Project> graph = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .orderBy(Schema.Projects.ID.asc())
        .limit(50)
        .with(TASKS)
        .with(MEMBERS)
        .fetch();
```

For a non-empty root page where every edge fits one bind-budgeted batch, the
one-batch statement contract is:

| Statement | Purpose |
|---:|---|
| 1 | project roots |
| 2 | all tasks for all project roots |
| 3 | all assignees for all returned tasks |
| 4 | all members for all project roots |

If an edge has more keys than one batch can hold, that edge uses additional
statements. The loader never falls back to one statement per parent.

Result lookups retain the configured graph:

```java
Task task = graph.related(TASKS, graph.roots().getFirst()).getFirst();
Optional<User> assignee = graph.one(ASSIGNEE, task);
```

## Nested query-object graphs

The lower-level `RelationQuery`/`RelationEdge` API supports custom key
extractors and mappers. A `with(Relation, nested -> ...)` call creates nested
edges without per-parent statements:

```java
RelationResult<Project> result = db.query(
                Select.from(Schema.Projects.TABLE)
                        .select(
                                Schema.Projects.TENANT_ID
                                        .as("tenantId"),
                                Schema.Projects.ID.as("id"),
                                Schema.Projects.NAME.as("name"))
                        .where(Schema.Projects.TENANT_ID.eq("acme")),
                Project.class)
        .with(projectTasks, tasks -> tasks.with(taskAssignee))
        .with(projectMembers)
        .fetch();
```

The descriptors must be bound to the query's actual source table.
