---
layout: default
title: Home
permalink: /
---

# Drizzql

Typed schema declarations, SQL building, thin JDBC execution, and explicit
batched relationship loading for Java 21.

Drizzql keeps query shapes in Java's type system, renders dialect-aware SQL and
ordered bind descriptors, and executes through a caller-owned `DataSource`.

[Get started](usage/get-started.md) · [Browse the guides](usage/README.md)

## What is included

- **Schema:** typed columns, nullability, ordered composite keys, foreign keys,
  and table aliases.
- **Repository:** record/Bean entity CRUD, generated keys, returning rows,
  batches, conflicts, typed updates, and transaction-scoped operations.
- **SQL:** advanced immutable query builders with typed expressions,
  assignments, projections, ordering, and pagination.
- **JDBC:** connection ownership, transactions, savepoints, codecs, query
  logging, and record mapping.
- **Relations:** schema-owned key/cardinality descriptors with
  repository-owned projections, ordering, and batched loading.
- **Spring:** auto-configuration and participation in Spring-managed
  transactions.
- **Migrations:** reviewable structural SQL generation and read-only schema
  drift checks.

## First repository query

```java
record Task(long id, String title) {}

final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
TaskRepository tasksRepository = new TaskRepository(db);

List<Task> tasks = tasksRepository.select()
        .where(Tasks.TITLE.like("release%"))
        .orderBy(Tasks.ID.asc())
        .limit(20)
        .list();
```

## Guides

1. [Get started](usage/get-started.md)
2. [Define a schema](usage/schema.md)
3. [Use repositories](usage/repository.md)
4. [Query data directly](usage/query-data.md)
5. [Load relations](usage/relations.md)
6. [Manage connections and transactions](usage/database-connections.md)
7. [Generate and apply migrations](usage/migration.md)

Also see the [compatibility matrix](compatibility.md) and
[SQLite benchmark](benchmarks.md).

## Source

Browse the [repository on GitHub](https://github.com/chhornponleu/drizzql).
Runnable examples live in the
[core demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-core)
and
[Spring demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-spring).
