---
layout: docs
title: Update
description: Update one entity or selected columns with guarded typed builders.
permalink: /repositories/update/
status: supported
toc: true
---

## Update an entity

`update(entity)` derives its condition from the complete primary key.

```java
Task revised = new Task(
        existing.tenantId(),
        existing.id(),
        existing.projectId(),
        existing.assigneeId(),
        "Revised title");

int changed = tasks.update(revised).execute();
```

```sql
UPDATE "tasks"
SET "project_id" = ?, "assignee_id" = ?, "title" = ?
WHERE ("tasks"."tenant_id" = ? AND "tasks"."id" = ?)
```

Binds: `[41L, null, "Revised title", "acme", 12L]`

Result: `changed = 1`, or `0` when the key no longer exists.

Every mapped non-key, non-generated column is assigned. Drizzql has no dirty
tracking, version column, optimistic lock, or automatic comparison with a
previously loaded snapshot.

## Update selected columns

Criteria updates are explicit and guarded:

```java
int changed = tasks.update()
        .set(Schema.Tasks.TITLE, "Completed")
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .andWhere(Schema.Tasks.ID.eq(12L))
        .execute();
```

The setters are type checked, and `.execute()` or `.returning()` fails unless a
`where(...)` condition was supplied. Add more criteria with `andWhere(...)`,
or build one condition with `.and(...)`.

## Return changed rows

PostgreSQL and SQLite can return every matched row:

```java
List<Task> returned = tasks.update()
        .set(Schema.Tasks.TITLE, "Completed")
        .where(Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .returning();
```

The full-entity form returns one `Task`; the criteria form returns a
`List<Task>`. MySQL 8.4 supports affected-row counts only and rejects
`returning()` before executing the mutation.
