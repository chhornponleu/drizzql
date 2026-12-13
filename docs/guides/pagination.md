---
layout: docs
title: Pagination
description: Use deterministic LIMIT/OFFSET pages, keyset filters, and root-level pagination for relation graphs.
permalink: /guides/pagination/
status: supported
toc: true
---

All three Drizzql dialects render pagination as bound `LIMIT ? OFFSET ?`.

## Offset pages

```java
List<Task> page = tasks.select()
        .where(Tasks.PROJECT_ID.eq(projectId))
        .orderBy(Tasks.ID.asc())
        .limit(pageSize)
        .offset(pageNumber * pageSize)
        .list();
```

Both `.limit(...)` and `.offset(...)` reject negative numbers. Rendering an
offset without a limit fails with `OFFSET requires an explicit LIMIT`.

Always use a deterministic `orderBy(...)`. If the selected ordering is not
unique, add a unique trailing key:

```java
.orderBy(Tasks.ID.desc())
```

`Ordering` values are produced by the column's actual ordering methods; the
pagination API itself has no cursor, count, or page-result wrapper.

## Keyset pages

For stable traversal through a large table, keep the last unique ordering value
and use the comparable column filter:

```java
List<Task> next = tasks.select()
        .where(Tasks.ID.gt(lastSeenId))
        .orderBy(Tasks.ID.asc())
        .limit(pageSize)
        .list();
```

For multi-column ordering, construct the required `Condition` with `.and(...)`
and `.or(...)`; there is no built-in seek/cursor encoder. Encode, validate, and
sign public cursor values at the application boundary if clients must resume
from an opaque token.

Offset pagination can become more expensive as the offset grows. Choose a
keyset rule when insert/delete activity or deep traversal makes a numeric page
unstable.

## Page roots before relations

`RepositoryRelation` does not support pagination on child queries:

```java
projects.select()
        .orderBy(Projects.ID.asc())
        .limit(50)
        .offset(100)
        .with(ProjectRelations.TASKS)
        .fetch();
```

The relation loader rejects a child query with `hasPagination()`:
`Per-relationship pagination is not supported; page roots instead`.

Paging the roots gives each selected parent all related rows within the loaded
edge. If an application needs only a child page, make that child table the root
of another query and define that child count/order/continuation explicitly.

## Bind budgets and counts

Relation lookups are split with the dialect's relation bind limit:

- PostgreSQL: 32,767;
- MySQL 8.4: 65,535;
- SQLite: 999.

The pagination values themselves are bound JDBC parameters. Drizzql does not
provide a `count()` terminal. Issue a separately designed count query, and
document whether approximate or snapshot counts are acceptable.

