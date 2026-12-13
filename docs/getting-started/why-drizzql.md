---
layout: docs
title: Why Drizzql?
description: Understand the problems Drizzql solves and the trade-offs of its explicit SQL model.
permalink: /getting-started/why-drizzql/
status: supported
toc: true
---

Drizzql is intended for Java applications that want SQL to remain visible while
still benefiting from typed identifiers, typed values, and reusable mapping.

## SQL stays inspectable

A schema column is a Java reference, but the emitted statement is ordinary
SQL. Builders are immutable, and `render(...)` is available without executing
anything:

```java
RenderedQuery query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .orderBy(Schema.Tasks.ID.asc())
        .limit(20)
        .render(Dialects.POSTGRESQL);

String sql = query.sql();
List<Bind<?>> binds = query.binds();
```

For PostgreSQL, the shape is:

```sql
SELECT "tasks"."id", "tasks"."title"
FROM "tasks"
WHERE "tasks"."tenant_id" = ?
ORDER BY "tasks"."id" ASC
LIMIT ?
```

The tenant and limit are binds. Rendering is separate from execution, so it
is possible to test generated statements and capability failures without
opening a connection.

## The compiler catches category errors

Every column carries its Java type. This permits `Schema.Tasks.TITLE.eq(...)`,
but not a string value for `Schema.Tasks.ID.eq(...)`. A string column cannot be
assigned to a numeric column, and numeric ordering operators are available
only on `ComparableColumn` references.

```java
Condition titleFilter = Schema.Tasks.TITLE.like("release%");
Condition taskFilter = Schema.Tasks.ID.gte(100L);

// Does not compile: Long is required.
// Condition invalid = Schema.Tasks.ID.eq("100");
```

Java types are not the whole boundary. Nullability, property names, key size,
column ownership, and alias ownership are validated at runtime, and the live
database can still differ from the Java declaration. Keep migrations and
drift checks in the deployment process.

## Repositories are useful without becoming an ORM

Concrete `DrizzqlRepository<T>` subclasses provide common entity CRUD and
mapping for records or JavaBeans:

```java
final class TaskRepository
        extends DrizzqlRepository<ProjectGraph.Task> {
    TaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}
```

Calling `select()`, `insert()`, `update()`, or `delete()` does not attach an
entity to a session. Repeated reads create new Java values. Writes are
statements you explicitly execute; changes to a returned record do not become
automatic database updates.

Relationship loading is also explicit. A repository relation declares the
source and target models, child projection, ordering, and nested relations.
Drizzql batches relation lookups instead of maintaining an implicit graph.

## Predictable limits

Drizzql favors a small, implemented SQL surface. It does not currently expose:

- raw SQL fragments or user-defined SQL expressions;
- aggregation, grouping, `DISTINCT`, CTEs, subqueries, or set operations;
- interface repositories, convention-derived finder methods, or proxies;
- migration application or automatic schema synchronization;
- ORM state tracking or optimistic-lock handling.

Some dialect features differ. In particular, MySQL 8.4 does not provide
`RETURNING` in the current Drizzql API, while PostgreSQL and SQLite do. The
driver and database still determine the behavior of less portable SQL.

Choose Drizzql when explicit statements, inspectable binds, and a thin JDBC
layer are more valuable than implicit persistence behavior. Continue with
[Installation](installation.md).

