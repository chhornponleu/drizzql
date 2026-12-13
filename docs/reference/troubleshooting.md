---
layout: docs
title: Troubleshooting
description: Diagnose Drizzql compilation, rendering, mapping, dialect, connection, relation, Spring, and Schema Kit problems.
permalink: /reference/troubleshooting/
status: supported
toc: true
---

## Support boundary

- **Supported:** diagnosis for the checked-in public APIs, tests, Spring starter, and Schema Kit.
- **Limited:** JDBC and database error messages remain driver-specific.
- **Unsupported:** relying on ORM-style state, hidden SQL, or automatic repair of a partially applied migration.

## Compilation errors

### A numeric column has no `like(...)`

`like(...)` exists on `StringColumn`, not `ComparableColumn<Long>`. Use a
typed string column or an explicit mapping type appropriate for the schema.

### A `set(...)` value has the wrong type

```java
Update.table(Tasks.TABLE).set(Tasks.ID, "wrong");
```

The generic signature expects the column's Java type. Fix the Java value rather
than casting through an unrelated type.

### `db.select(table)` does not compile

Table-first execution is not part of the current core API. Use:

```java
db.select(Select.from(table).select(...), mapper)
```

or a concrete `DrizzqlRepository<T>`.

### A repository generic cannot be resolved

The ordinary constructor resolves the entity class only from a direct
`DrizzqlRepository<ConcreteType>` superclass declaration. Use an explicit
`RepositoryMapping<T>` when an indirect generic hierarchy prevents discovery.

## Rendering and validation errors

### `A SELECT must project at least one expression`

Add `.select(...)` to the query object. Repository `.list()` automatically
adds the complete mapped entity projections when none were selected.

### `UPDATE requires an explicit WHERE condition`

Add a typed guard. The same rule applies to DELETE and to repository criteria
mutations at terminal invocation.

### `OFFSET requires an explicit LIMIT`

Drizzql renders offset only with a preceding limit. Add a nonnegative limit or
use another pagination strategy.

### A column belongs to an unbound table

Check table identity, especially with aliases:

```java
Table alias = Tasks.TABLE.as("t2");
Column<Long> aliasId = alias.column(Tasks.ID);
```

Join and use the rebound column. Do not reuse the original column as if the
alias rebinding were automatic.

### A returned-row operation is unsupported

The MySQL 8.4 profile has no DML `RETURNING`. Use the normal affected-row path
or `generatedKey(...)` for one inserted identity value.

## Mapping errors

### Missing record component

Project or alias a result label that exactly matches the record component:

```java
Schema.Tasks.TENANT_ID.as("tenantId")
```

The record mapper matches labels, not column declaration order.

### Duplicate result labels

Use projection aliases that are unique. This is common when joining two tables
that expose columns with the same physical name.

### SQL `NULL` cannot map to a primitive

Use a boxed component/property such as `Long`, `Integer`, or `Boolean`, or
filter/coalesce at the database boundary. Drizzql does not synthesize Java
defaults for primitive nulls.

### A JavaBean will not construct or map

Repository beans need:

- a no-argument constructor;
- readable getters;
- writable setters for mapped properties.

Explicitly map renamed properties and ignore view-only properties through
`RepositoryMapping`.

## Transaction and connection problems

### Connection acquire/release counts differ

A custom manager must end exactly the acquisition it receives. Top-level
operations call acquire and release once. Nested savepoint transactions do
not acquire another connection.

### Transaction handle no longer works

Do not retain `Transaction` or `RepositorySession` after the callback. All
operations must occur inside the callback's scope.

### Work rolled back after a logger failure

A pre-query logger failure prevents the statement and propagates through the
transaction. A completion logger failure can also fail the enclosing callback.
For standalone writes, the completion failure can be observed after the write
has already happened.

### Spring and `JdbcTemplate` do not share writes

Verify that:

- the starter selected the intended `DataSource`;
- the transaction manager wraps that same DataSource;
- the outer method is actually intercepted by Spring transaction advice;
- the repository uses the auto-configured `Drizzql` bean rather than an
  unrelated manual instance.

## Spring auto-configuration problems

### `Expected one DataSource ...`

Set:

```yaml
drizzql:
  data-source: selectedDataSource
```

The value is the exact Spring bean name.

### No `Drizzql` bean

Auto-configuration requires a `DataSource` and
`PlatformTransactionManager`. Verify the core DataSource class path and starter
dependency, and provide a manager bean in custom contexts.

### Unknown dialect

Set `drizzql.dialect` explicitly to `postgresql`, `mysql`, or `sqlite`. Do not
use an engine name outside the documented accepted aliases.

## Relation problems

### Too many statements

One child SELECT per edge is the normal target when its keys fit. Additional
statements are expected when the bind budget splits a large or composite key
set. An N+1 sequence per parent is not the relation loader's normal contract.

### Bind budget cannot hold one key

Reduce fixed `WHERE`/join binds or increase the explicit lower-level budget up
to the dialect cap. Every batch must hold fixed binds plus one complete key.

### Child pagination is rejected

Page roots instead. Per-child pagination is intentionally unsupported because
one SQL graph edge does not preserve per-parent page semantics.

### Graph appears inconsistent

Run the root and relations in a transaction with the required isolation.
Sharing a connection does not override the database's isolation policy.

## Schema Kit and CLI

### No SQL is written

Generation refuses output when any review item exists. Resolve the review and
create explicit migration SQL before rerunning.

### Drift remains after applying SQL

Check all managed tables, columns, keys, indexes, unsupported live objects, and
schema/table name targeting. The checker does not validate data, defaults,
identity generation, migration history, or Flyway checksums.

### Unsupported JDBC metadata type

The current reader maps a fixed set of JDBC metadata types. Capture the driver,
type name, JDBC numeric type, engine version, and exact column definition
before extending the mapping.

### MySQL migration partially applied

MySQL DDL can commit implicitly. Inspect live objects, repair the schema with a
reviewed migration, and reconcile Flyway history before retrying. Do not assume
the failed transaction rolled back earlier DDL.

See [errors](errors.md) and [common pitfalls](../advanced/common-pitfalls.md).
