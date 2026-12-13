---
layout: docs
title: Ordering and pagination
description: Order typed expressions and bind limits and offsets.
permalink: /query-builder/ordering-and-pagination/
status: supported
toc: true
---

## Order the result

Ordering methods belong to expressions:

```java
Select query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .orderBy(
                Schema.Tasks.ID.asc(),
                Schema.Tasks.TITLE.desc());
```

```sql
SELECT "tasks"."id", "tasks"."title"
FROM "tasks"
WHERE "tasks"."tenant_id" = ?
ORDER BY "tasks"."id" ASC, "tasks"."title" DESC
```

Binds: `["acme"]`

For stable pagination, end with a unique tie-breaker, typically the full
primary key.

## Limit and offset

```java
Select page = query
        .limit(25)
        .offset(50);
```

PostgreSQL and SQLite:

```sql
LIMIT ? OFFSET ?
```

Binds appended to the condition values: `[25L, 50L]`.

`limit` and `offset` reject negative values. `offset(...)` requires an
explicit limit at render time. Values are prepared-statement binds, not
interpolated SQL.

For keyset pagination, express the cursor with `gt`, `gte`, `lt`, `lte`, `and`,
and `or`. Drizzql does not define a page abstraction or cursor token.

## Relation pagination

Select pagination is allowed on graph roots. Child `Select` objects used by a
relation cannot contain `limit` or `offset`; `RelationLoader` rejects them.
Per-child pages would make the one-batch statement contract ambiguous. Page
the root query instead.
