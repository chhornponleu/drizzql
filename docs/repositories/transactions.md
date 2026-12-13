---
layout: docs
title: Transactions
description: Scope repositories to one explicit JDBC transaction.
permalink: /repositories/transactions/
status: supported
toc: true
---

## Standalone transaction

`Drizzql.transaction(...)` owns one connection and commits the callback's return
value. Any thrown failure rolls the connection back.

```java
Task created = db.transaction(tx -> {
    var projectStore = projects.using(tx);
    var taskStore = tasks.using(tx);

    Project project = projectStore.insert(
                    new Project("acme", 41L, "Launch"))
            .returning();
    return taskStore.insert(new Task(
                    "acme", 0L, project.id(), null, "Write docs"))
            .returning();
});
```

The returned repository from `using(tx)` is a `RepositorySession<T>`. Use it
inside the callback so every select and mutation shares that transaction's
connection. A scoped handle must not escape the callback; it becomes inactive
when the transaction closes.

Result: committed `Task[...]`, or no partial `project`/`task` insert if either
statement throws.

Nested calls to `tx.transaction(...)` use a JDBC savepoint when the driver
supports savepoints.

## Transactional relation reads

The graph loader can also share the transaction:

```java
RelationResult<Project> graph = db.transaction(tx ->
        projects.using(tx).select()
                .where(Schema.Projects.TENANT_ID.eq("acme"))
                .with(ProjectRelations.TASKS)
                .with(ProjectRelations.MEMBERS)
                .fetch());
```

This keeps the root page and every relation batch on one connection without
mutating the returned entities. Repositories do not start hidden transactions,
and the standalone transaction helper does not change the connection's
isolation policy. Choose isolation and rollback rules at the service boundary.
