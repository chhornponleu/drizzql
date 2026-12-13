---
layout: docs
title: Select and find
description: Select typed entities, projections, first rows, and primary keys.
permalink: /repositories/select-and-find/
status: supported
toc: true
---

## List entities

`select()` starts from the repository table and maps every table column when
no projection is supplied.

```java
List<Task> page = tasks.select()
        .where(Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .orderBy(Schema.Tasks.ID.asc())
        .limit(25)
        .offset(0)
        .list();
```

```sql
SELECT "tasks"."tenant_id", "tasks"."id", "tasks"."project_id",
       "tasks"."assignee_id", "tasks"."title"
FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
ORDER BY "tasks"."id" ASC
LIMIT ? OFFSET ?
```

Binds: `["acme", 41L, 25L, 0L]`

Result: `List<Task>` in the requested order.

## Find one row

```java
Optional<Task> first = tasks.select()
        .where(Schema.Tasks.TITLE.like("release%"))
        .orderBy(Schema.Tasks.ID.asc())
        .first();

Optional<Task> byKey = tasks.findByKey("acme", 12L);
```

`first()` preserves the query's conditions and ordering, applies `LIMIT 1`,
and returns `Optional.empty()` when no row matches. `findByKey(...)` validates
both the number and Java types of the supplied values. The composite task key
is passed as tenant first, then id.

## Map an explicit projection

Call `list(Dto.class)` when the select projects only part of the entity.
Projection aliases must match the DTO record components.

```java
public record TaskLabel(long id, String title) {}

List<TaskLabel> labels = tasks.select()
        .select(Schema.Tasks.ID.as("id"),
                Schema.Tasks.TITLE.as("title"))
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .list(TaskLabel.class);
```

```sql
SELECT "tasks"."id" AS "id", "tasks"."title" AS "title"
FROM "tasks"
WHERE "tasks"."tenant_id" = ?
```

Binds: `["acme"]`

Result: `[TaskLabel[id=12, title=Write docs]]`

`select()` does not add `DISTINCT`, grouping, or aggregate expressions. Compose
those only when a future query feature supports them; raw SQL fallbacks are
not exposed by the core API.
