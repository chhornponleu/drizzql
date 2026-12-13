---
layout: docs
title: Many-to-one
description: Load optional task assignees from a full composite source key.
permalink: /relations/many-to-one/
status: supported
toc: true
---

## Define the edge

The parent row owns the foreign-key columns. The target key is the referenced
row's identity:

```java
public static final Relationship ASSIGNEE =
        Relationship.manyToOne(
                Schema.Tasks.ASSIGNEE_KEY,
                Schema.Users.KEY);

public static final RepositoryRelation<Task, User> TASK_ASSIGNEE =
        RepositoryRelation.of(
                Task.class,
                ASSIGNEE,
                User.class);
```

With a nullable `assignee_id`, a missing key is a valid relationship state.

## Read zero or one target

```java
RelationResult<Task> graph = tasks.select()
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .with(TASK_ASSIGNEE)
        .fetch();

Optional<User> assignee =
        graph.one(TASK_ASSIGNEE, graph.roots().getFirst());
```

For assigned tasks, the batched lookup is:

```sql
SELECT "users"."tenant_id", "users"."id", "users"."name"
FROM "users"
WHERE (("users"."tenant_id" = ? AND "users"."id" = ?)
    OR ("users"."tenant_id" = ? AND "users"."id" = ?))
```

Binds: `["acme", 3L, "acme", 8L]`

Result: `Optional<User>`, or `Optional.empty()` when the source key contains
SQL `NULL`.

## Cardinality check

The loader batches all non-null distinct source keys. If a parent key maps to
more than one target row, `fetch()` fails with `IllegalStateException`; Drizzql
does not silently choose the first row. Define a key that is unique in the
database.

There is no dedicated one-to-one relationship descriptor. A one-to-one model
can use the same many-to-one loading shape and enforce uniqueness in the
database.
