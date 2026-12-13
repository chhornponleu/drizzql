---
layout: docs
title: Delete
description: Delete entities by key or rows by an explicit typed condition.
permalink: /repositories/delete/
status: supported
toc: true
---

## Delete an entity

The repository derives a complete primary-key predicate from the entity.
Every key property must be non-null.

```java
int changed = tasks.delete(existing).execute();
```

```sql
DELETE FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."id" = ?)
```

Binds: `["acme", 12L]`

Result: `changed = 1`, or `0` when no row has that key.

## Delete by condition

Criteria deletes require `where(...)` at the terminal:

```java
int changed = tasks.delete()
        .where(Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .execute();
```

Calling `tasks.delete().execute()` throws `IllegalStateException` before any
statement is rendered. This guard prevents an accidental unqualified delete;
the core query builder applies the same explicit-where rule.

## Return deleted rows

PostgreSQL and SQLite can return the removed entities:

```java
Task removed = tasks.delete(existing).returning();

List<Task> removedForProject = tasks.delete()
        .where(Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .returning();
```

The entity form requires exactly one returned row. The criteria form returns
zero or more rows. MySQL 8.4 does not support mutation `RETURNING`, so use
`.execute()` for an affected-row count and select before deletion only if the
application truly needs the old values.
