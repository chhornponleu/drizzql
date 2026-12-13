---
layout: docs
title: Type safety
description: Understand which Drizzql mistakes are compile-time errors and which are validated at render, mapping, or database execution time.
permalink: /concepts/type-safety/
status: supported
toc: true
---

Drizzql carries type information in every `Column<T>`. This prevents values
from crossing the most common Java/SQL boundary incorrectly without changing
the fact that each emitted statement is ordinary SQL.

## Compile-time column types

The canonical `Schema.Tasks.ID` is a `ComparableColumn<Long>`, while
`Schema.Tasks.TITLE` is a `StringColumn`. Method signatures use those types:

```java
Condition numeric = Schema.Tasks.ID.gte(100L);
Condition text = Schema.Tasks.TITLE.like("release%");

Update rename = Update.table(Schema.Tasks.TABLE)
        .set(Schema.Tasks.TITLE, "Release")
        .where(Schema.Tasks.ID.eq(10L));

// These statements do not compile:
// Condition wrongValue = Schema.Tasks.ID.eq("10");
// Update wrongAssignment = Update.table(Schema.Tasks.TABLE)
//         .set(Schema.Tasks.ID, "10");
```

`ComparableColumn<T>` adds `lt`, `lte`, `gt`, and `gte`. `StringColumn` adds
`like`. Every `Expression<T>` provides equality, inequality, `in`, null tests,
ordering, and projection aliases.

`Schema.Tasks.ID.eq(Schema.Tasks.PROJECT_ID)` compares two `Long` expressions.
An attempt to compare `ID` with a string expression cannot satisfy the generic
signature.

## Column ownership

Compile-time types do not by themselves identify a table. Drizzql therefore
checks identity while rendering:

```java
Table otherTask = Schema.Tasks.TABLE.as("other_task");
Column<Long> otherId = otherTask.column(Schema.Tasks.ID);

Select join = Select.from(Schema.Tasks.TABLE)
        .innerJoin(
                otherTask,
                Schema.Tasks.PROJECT_ID.eq(
                        otherTask.column(Schema.Tasks.PROJECT_ID)))
        .select(Schema.Tasks.ID, otherId);
```

An original `Tasks.ID` cannot be used as an expression belonging to
`other_task`; the rebound `otherId` is required. A repository must also use an
original table, not an alias.

## Entity mapping

Repository mapping removes underscores and compares names without case. For
example:

```text
tenant_id -> tenantId
project_id -> projectId
```

The Java property type must match the column's boxed type exactly. Primitive
`long` and `Long` are treated as the matching property type for reading and
writing, but only a boxed `Long` can represent SQL `NULL`.

Records and JavaBeans must expose every declared column. Additional properties
must be ignored or mapped explicitly with `RepositoryMapping`. Duplicate
normalized names, missing properties, wrong types, and a missing key are
startup-time errors rather than query-time guesses.

## Runtime validation

Some conditions cannot be expressed by Java's type system:

- `eq(null)` fails; use `isNull()` instead;
- a composite key receives exactly the declared number of `Object...` values;
- aliased and original table references must be used consistently;
- an `UPDATE` or `DELETE` needs an explicit condition;
- an insert or relation key cannot contain an unexpected value type;
- a primitive result property cannot receive SQL `NULL`.

Empty `in(...)` lists produce a false condition (`1 = 0`) rather than malformed
SQL.

## Where the guarantees stop

The Java declaration is not proof that the live database agrees with it.
Drizzql cannot infer missing columns, index usage, uniqueness, check
constraints, or a foreign-key's actual delete action from a `Column`.

The current public DSL also has no raw expression, aggregate, `GROUP BY`,
`DISTINCT`, subquery, CTE, or set-operation builder. It intentionally rejects
unsupported expression objects at render time instead of treating them as raw
SQL.

For the final value boundary, each driver and codec must support the declared
Java type, `SqlType`, and dialect. See [Data types](../schema/data-types.md).

Next: [SQL generation and binds](sql-generation-and-binds.md).

