---
layout: docs
title: Select
description: Render and execute immutable typed SELECT query objects.
permalink: /query-builder/select/
status: supported
toc: true
---

## Build a select

`Select.from(...)` requires an explicit projection before it is rendered.
Each fluent call returns a new query state.

```java
public record TaskRow(
        String tenantId,
        long id,
        String title) {}

Select query = Select.from(Schema.Tasks.TABLE)
        .select(
                Schema.Tasks.TENANT_ID.as("tenantId"),
                Schema.Tasks.ID.as("id"),
                Schema.Tasks.TITLE.as("title"))
        .where(
                Schema.Tasks.TENANT_ID.eq("acme")
                        .and(Schema.Tasks.PROJECT_ID.eq(41L)))
        .orderBy(Schema.Tasks.ID.desc())
        .limit(25)
        .offset(0);

List<TaskRow> rows = db.select(query, TaskRow.class);
```

```sql
SELECT "tasks"."tenant_id" AS "tenantId",
       "tasks"."id" AS "id",
       "tasks"."title" AS "title"
FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
ORDER BY "tasks"."id" DESC
LIMIT ? OFFSET ?
```

Binds: `["acme", 41L, 25L, 0L]`

Result: `List<TaskRow>` in descending id order.

## Projection controls

Call `.selectAll()` to project every column from the one root table. Repeated
`select(...)` calls append projections; they do not replace previous ones.

```java
Select allTaskColumns = Select.from(Schema.Tasks.TABLE)
        .selectAll()
        .where(Schema.Tasks.TENANT_ID.eq("acme"));
```

Aliases determine result labels and are useful for record mapping:

```java
Select summary = Select.from(Schema.Tasks.TABLE)
        .select(
                Schema.Tasks.ID.as("id"),
                Schema.Tasks.TITLE.as("title"));
```

`Records.mapper` matches result labels exactly to record component names.
Underscore column names therefore need aliases for camel-case Java components.

## Inspect without executing

```java
RenderedQuery rendered = query.render(Dialects.POSTGRESQL);
String sql = rendered.sql();
List<Bind<?>> binds = rendered.binds();
```

Rendering performs table-binding and dialect capability checks. Drizzql values
are always emitted as placeholders, while identifiers come from schema objects;
there is no raw SQL expression accepted by `Select`.

`Select` is not an expression, so it cannot currently be nested as a subquery.
There are no distinct, aggregate, grouping, having, window, or set-operation
operators in the current query API.
