---
layout: docs
title: Large datasets and bind budgets
description: Plan pagination, relation batches, multi-row writes, and dialect bind limits for large workloads.
permalink: /advanced/large-datasets-and-bind-budgets/
status: limited
toc: true
---

## Support boundary

- **Supported:** paged selects, batched relations, JDBC batches, and explicit relation bind budgets.
- **Limited:** Drizzql materializes select results; ordinary multi-row SQL and `IN` conditions are not automatically chunked.
- **Unsupported:** cursor streaming, per-child relation pagination, and automatic global rewrites for oversized bind lists.

## Dialect bind limits

Drizzql's relation loader uses these built-in conservative limits:

| Dialect profile | Bind budget |
|---|---:|
| PostgreSQL | 32,767 |
| MySQL 8.4 | 65,535 |
| SQLite | 999 |

These are profile values used by Drizzql, not a guarantee that every driver,
engine build, proxy, or server setting accepts an equivalent statement.

## Page root results

Repository `select()` and `Drizzql.select(...)` return materialized `List<T>`
values. For an unbounded data set, use deterministic root pagination:

```java
List<Task> page = tasks.select()
        .where(Tasks.TENANT_ID.eq(tenantId))
        .orderBy(Tasks.ID.asc())
        .limit(500)
        .offset(0)
        .list();
```

Use a stable, unique tie-breaker in ordering. `offset(...)` is accepted only
when the rendered query also has an explicit `limit(...)`.

The relation API deliberately rejects pagination on child queries. Page the
root entity and request the child graph for that page.

## How relation batching budgets binds

`RelationLoader` deduplicates full source keys, removes null keys, and emits no
relationship SELECT when the root set is empty. For each relationship edge it:

1. Counts binds already used by the child `WHERE` and join conditions.
2. Chooses the smaller of the configured budget and the dialect limit.
3. Subtracts fixed binds.
4. Divides the remaining capacity by the complete lookup-key arity.

For composite key arity `k`, fixed bind count `f`, and effective budget `B`,
the loader permits:

```text
keysPerBatch = floor((B - f) / k)
```

It throws `IllegalArgumentException` if the budget cannot hold the fixed binds
plus one complete lookup key. Multi-column keys become batched equality/OR
groups; single-column keys use an `IN` list.

## Configure a lower relation budget

The lower-level loader exposes `RelationOptions`:

```java
RelatedRows<ProjectGraph.Project, ProjectGraph.Task> related =
        new RelationLoader(db).load(
        Schema.Projects.TASKS,
        projects,
        project -> RowKey.of(project.tenantId(), project.id()),
        Select.from(Tasks.TABLE)
                .select(
                        Tasks.TENANT_ID,
                        Tasks.ID,
                        Tasks.PROJECT_ID,
                        Tasks.ASSIGNEE_ID,
                        Tasks.TITLE)
                .where(Tasks.TITLE.like("release%")),
        Records.mapper(ProjectGraph.Task.class),
        RelationOptions.bindBudget(500));
```

A configured budget can lower the dialect budget but cannot raise it. The
default is the selected dialect's limit.

Repository `with(...).fetch()` and the higher-level `RelationQuery` DSL use the
default relation budget. Use the lower-level `RelationLoader.load(...)`
overload when a smaller explicit budget is required.

## Statement behavior

Without fixed filters or splitting, a graph executes one root SELECT plus one
SELECT for each requested relation edge. An empty root page executes only the
root SELECT. Splitting occurs per relationship edge, so two batches for an edge
add one statement, not one statement per parent.

For 11 composite root keys, a fixed bind, arity 2, and budget 21:

```text
floor((21 - 1) / 2) = 10 keys per batch
```

The edge uses two child SELECTs. The shared relation tests assert this
behavior.

## Other large-input forms

Ordinary `column.in(values)` does not split itself by dialect. A multi-value
`Insert.values(...)` is one SQL statement, and `insertAll(...)` requires all
rows to use the same included column shape. Chunk those operations in
application code before reaching the renderer.

`insertBatch(...)` and `updateBatch(...)` return ordered `int[]` values and can
group compatible consecutive statements into JDBC batches. They are not
automatically transactional; wrap an application chunk in a transaction when
all rows must succeed or fail together.

Generated-key retrieval and returned-row results are unavailable as JDBC batch
terminals. Use ordinary one-row operations, a single multi-row
`insertAll(...).returning()` statement, or another reviewed flow.

See [performance](performance.md) for choosing between chunks, JDBC batches,
and single multi-row statements.
