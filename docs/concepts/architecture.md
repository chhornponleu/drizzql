---
layout: docs
title: Architecture
description: Follow a Drizzql operation from schema references through SQL rendering, JDBC execution, and mapping.
permalink: /concepts/architecture/
status: supported
toc: true
---

Drizzql has four main layers. They share metadata and Java values, but each
layer has a narrow responsibility.

```text
Table and Column metadata
        ↓
repository or immutable query object
        ↓
dialect-aware SQL renderer + ordered binds
        ↓
JDBC executor + record or JavaBean mapper
```

## Schema metadata

A `Table` owns column objects. Each `Column<T>` stores:

- the exact table reference;
- its physical name;
- the Java type and `SqlType`;
- nullability;
- generated/defaulted markers.

The canonical [tenant schema](../schema/tables-and-columns.md) uses composite
keys and `Long` identifiers. `Schema.Projects.TENANT_ID` is a column identity,
not merely the string `"tenant_id"`.

This metadata is used for query validation. It is not a reflection of the
live database and is not a migration engine.

## Query formation

The repository API and the query-object API create the same immutable objects:
`Select`, `Insert`, `Update`, and `Delete`.

```java
Select query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .andWhere(Schema.Tasks.PROJECT_ID.eq(42L));
```

`select(...)`, `where(...)`, `limit(...)`, and assignment methods return new
states. Existing query values are not mutated, so a filtered query can be
reused as the base of multiple statements.

Repositories add entity-aware rules around the objects: property-to-column
mapping, generated-column omission, primary-key update/delete conditions, and
mapped result rows.

## Rendering

Rendering happens for a selected `Dialect`:

```java
RenderedQuery rendered = query.render(Dialects.POSTGRESQL);
```

The renderer:

1. verifies that every column belongs to a table bound by the statement;
2. quotes schema, table, alias, column, and projection identifiers;
3. emits supported dialect syntax;
4. records literal values in bind order with Java and SQL types;
5. rejects known unsupported features before JDBC execution.

For this query, the SQL shape is:

```sql
SELECT "tasks"."id", "tasks"."title"
FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
```

The first bind is `"acme"`; the second is `42L`.

The public query model does not accept arbitrary SQL fragments. Expressions
that the renderer does not recognize fail rather than being inserted as raw
text.

## JDBC execution and mapping

`Drizzql` wraps a `ConnectionManager`. The standard implementation obtains and
closes connections from a `DataSource`. Each `JdbcOperations` execution:

- prepares the rendered SQL;
- binds values with the registry's typed JDBC codec;
- executes the statement;
- maps result rows;
- closes prepared resources.

Repository entity mapping supports records and JavaBeans. Direct execution can
use `db.select(query, RowType.class)` or a `RowMapper`.

There is no managed entity state after mapping. A returned record is an
ordinary Java object, and a detached JavaBean is ordinary too.

## Relationships and transactions

Repository relations are separate specifications. They declare cardinality,
keys, child projections, ordering, and nested relations. The relation loader
performs an explicit root select followed by bounded child lookups rather than
joining every graph level into one row set.

A core transaction keeps one connection for all `using(tx)` repository
sessions. The Spring starter obtains that connection through Spring's
`DataSourceUtils`, allowing `@Transactional` to coordinate work.

Next: [Type safety](type-safety.md) and
[SQL generation and binds](sql-generation-and-binds.md).

