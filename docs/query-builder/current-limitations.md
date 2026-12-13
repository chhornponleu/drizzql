---
layout: docs
title: Current limitations
description: Unsupported query, repository, and relational capabilities.
permalink: /query-builder/current-limitations/
status: limited
toc: true
---

## Query shapes

The current public query objects intentionally cover typed CRUD, filters,
ordering, pagination, joins, conflict actions, and batches. They do not accept
or render:

| Feature | Current status |
|---|---|
| `DISTINCT` | unsupported |
| aggregates, `GROUP BY`, `HAVING` | unsupported |
| subqueries and correlated subqueries | unsupported |
| raw SQL or arbitrary fragments | unsupported |
| `UNION`, `INTERSECT`, `EXCEPT` | unsupported |
| CTEs and window functions | unsupported |
| functions and arithmetic expressions | unsupported |
| `RETURNING` on MySQL 8.4 | unsupported |

For example, `Select` must not be wrapped as an `Expression`:

```java
// Unsupported: subquery expressions are not part of the API.
// Expression<Long> count = Select.from(...);
```

No SQL string execution method is exposed as an escape hatch. Use the repository
or JDBC layer deliberately only outside drizzql-core when a query requires an
unsupported shape.

## Database differences

`fullJoin(...)` emits `FULL JOIN`, but the selected database must implement it.
MySQL 8.4 does not. A Java builder method is not a promise that every database
accepts the rendered syntax.

Mutation `RETURNING` is available for PostgreSQL and SQLite. MySQL uses a JDBC
generated key for a single insert and affected-row counts elsewhere. Conflict
syntax is also dialect-specific: `ON CONFLICT` versus `ON DUPLICATE KEY`.

## Repository and relation boundaries

- Repositories are concrete `DrizzqlRepository<T>` classes; interface
  repositories are unsupported.
- Repository entity updates assign every mapped non-key, non-generated field;
  dirty tracking is unsupported.
- Relation loads are explicit graph fetches; lazy loading is unsupported.
- Child relations cannot have `limit`/`offset`; per-child pagination is
  unsupported.
- A relation has one-to-many, many-to-one, or many-to-many cardinality; there is
  no dedicated one-to-one descriptor.
- Joined selects do not become object graphs automatically, and relation fetch
  does not mutate entities.

Each unsupported item fails at the API shape, render validation, or dialect
capability boundary rather than silently changing query meaning.
