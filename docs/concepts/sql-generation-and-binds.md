---
layout: docs
title: SQL generation and binds
description: Inspect Drizzql SQL and its ordered, typed bind values for supported dialects.
permalink: /concepts/sql-generation-and-binds/
status: supported
toc: true
---

Query values are represented as literals in the query object and become JDBC
parameters in the rendered statement. Table and column identifiers are quoted
separately; user values never become identifier or statement fragments.

## Render without executing

```java
Select taskPage = Select.from(Schema.Tasks.TABLE)
        .select(
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.ID,
                Schema.Tasks.PROJECT_ID,
                Schema.Tasks.ASSIGNEE_ID,
                Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .andWhere(Schema.Tasks.PROJECT_ID.eq(42L))
        .orderBy(Schema.Tasks.ID.asc())
        .limit(20);

RenderedQuery rendered = taskPage.render(Dialects.SQLITE);
String sql = rendered.sql();
List<Bind<?>> binds = rendered.binds();
```

The generated SQLite statement is:

```sql
SELECT "tasks"."tenant_id", "tasks"."id", "tasks"."project_id",
       "tasks"."assignee_id", "tasks"."title"
FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
ORDER BY "tasks"."id" ASC
LIMIT ?
```

PostgreSQL uses the same double quotes. MySQL 8.4 renders the corresponding
identifiers with backticks.

## Bind metadata

`RenderedQuery.binds()` preserves statement order:

| Position | Java value | Java type | SQL type |
|---:|---|---|---|
| 1 | `"acme"` | `String` | `VARCHAR` |
| 2 | `42L` | `Long` | `BIGINT` |
| 3 | `20L` | `Long` | `BIGINT` |

Each `Bind<?>` also records the source expression. Execution selects a
`JdbcCodec` from the Java type, SQL type, and dialect. The bind value is not
rendered into the SQL shown above.

For a projection alias:

```java
Select aliasQuery = Select.from(Schema.Tasks.TABLE)
        .select(
                Schema.Tasks.ID,
                Schema.Tasks.TITLE.as("displayTitle"));
```

the rendered alias is quoted, but it is not a bind.

## Logging

`QueryLogger.log(sql, binds)` is called before JDBC preparation. Values may
contain credentials, tenant data, or personal information. Prefer logging only
the SQL and bind count unless sensitive-data handling is explicit.

`QueryLogger.onCompletion(...)` can observe SQL, binds, timing, and outcome
after execution through `QueryMetrics`. Apply the same sensitive-bind policy
to that callback.

## Supported guard rails

Rendering applies several deterministic rules:

- projection is required for a `SELECT`;
- `OFFSET` requires an explicit `LIMIT`;
- `UPDATE` and `DELETE` require an explicit `WHERE`;
- multi-row inserts use the same columns in the same order;
- `RETURNING` or generated-key retrieval is checked against the dialect;
- conflict syntax is checked against the dialect's conflict style;
- every column must belong to one of the exact bound table references.

Unsupported returning and conflict forms fail with
`UnsupportedDialectFeatureException` before a write executes.

## Bind limits and unsupported SQL

Dialect metadata records bind limits of 32,767 for PostgreSQL, 65,535 for
MySQL 8.4, and 999 for SQLite. Direct `Select`, `Insert`, `Update`, and `Delete`
objects do not currently split or reject oversized bind lists on their own.
Relationship loading does chunk child key lookups to the configured and
dialect-specific budget.

There is no raw-fragment insertion API. Aggregates, grouping, CTEs, subqueries,
set operations, and vendor-specific clauses must be implemented through
another JDBC path rather than guessed into a Drizzql query object.

Next: [Repositories vs query objects](repositories-vs-query-objects.md).

