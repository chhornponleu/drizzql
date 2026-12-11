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
- **SQL:** immutable select and CRUD builders with typed expressions,
  assignments, projections, ordering, and pagination.
- **JDBC:** connection ownership, transactions, savepoints, codecs, query
  logging, and record mapping.
- **Relations:** schema-owned one-to-many, many-to-one, and many-to-many
  descriptors loaded in batches without per-parent queries.
- **Spring:** auto-configuration and participation in Spring-managed
  transactions.
- **Migrations:** reviewable structural SQL generation and read-only schema
  drift checks.

## First query

```java
record Task(long id, String title) {}

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);

List<Task> tasks = db.select(
        Select.from(Tasks.TASKS)
                .select(Tasks.ID, Tasks.TITLE)
                .where(Tasks.TITLE.like("release%"))
                .orderBy(Tasks.ID.asc())
                .limit(20),
        Task.class);
```

## Guides

1. [Get started](usage/get-started.md)
2. [Define a schema](usage/schema.md)
3. [Query data](usage/query-data.md)
4. [Load relations](usage/relations.md)
5. [Manage connections and transactions](usage/database-connections.md)
6. [Generate and apply migrations](usage/migration.md)

Also see the [compatibility matrix](compatibility.md) and
[SQLite benchmark](benchmarks.md).

## Source

Browse the [repository on GitHub](https://github.com/chhornponleu/drizzql).
Runnable examples live in the
[core demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-core)
and
[Spring demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-spring).
