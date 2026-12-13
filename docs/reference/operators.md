---
layout: docs
title: Operators
description: Reference for the typed predicate, ordering, alias, and conflict expressions implemented by Drizzql.
permalink: /reference/operators/
status: supported
toc: true
---

## Support boundary

- **Supported:** equality, inequality, comparisons, `LIKE`, membership, null tests, boolean composition, ordering, and conflict `excluded` references.
- **Limited:** operator availability depends on the column's Java type; not every method accepts both values and expression operands.
- **Unsupported:** aggregate functions, arithmetic expression trees, `GROUP BY`, `HAVING`, subqueries, `DISTINCT`, and raw SQL operators.

## Expression predicates

Every `Expression<T>` supports these value or expression operations:

| Call | SQL shape | Value notes |
|---|---|---|
| `expression.eq(value)` | `= ?` | `value == null` is rejected |
| `expression.eq(otherExpression)` | `= expression` | Expressions use their typed references |
| `expression.notEq(value)` | `<> ?` | `value == null` is rejected |
| `expression.notEq(otherExpression)` | `<> expression` | Exact Java type must match |
| `expression.in(values...)` | `IN (?, ...)` | An empty collection renders a false condition |
| `expression.in(collection)` | `IN (?, ...)` | The collection is required and copied by the renderer |
| `expression.isNull()` | `IS NULL` | No bind |
| `expression.isNotNull()` | `IS NOT NULL` | No bind |

Do not represent SQL `NULL` with equality:

```java
Tasks.ASSIGNEE_ID.isNull()
Tasks.ASSIGNEE_ID.isNotNull()
```

## Comparable and string operators

`ComparableColumn<T>` adds:

- `lt(value)` and `lt(Expression<T>)`;
- `lte(value)`;
- `gt(value)`;
- `gte(value)`.

```java
Condition changed = Tasks.ID.gte(100L)
        .and(Tasks.ID.lt(nextPageId));
```

`StringColumn` adds:

- `like(String pattern)`;
- `like(Expression<String> pattern)`.

```java
Condition named = Tasks.TITLE.like("release%");
```

Patterns are bound values. Drizzql does not escape `%` or `_`; application
code decides whether those wildcard characters are literal or intentional.
There is no separate `notLike`, `ilike`, or `between` builder.

## Boolean composition

```java
Condition filter = Tasks.TITLE.like("release%")
        .and(
                Tasks.PROJECT_ID.eq(projectId)
                        .or(Tasks.ASSIGNEE_ID.eq(assigneeId)))
        .not();
```

`Condition.and(...)`, `or(...)`, and `not()` emit grouped SQL. The condition
objects are immutable.

`Condition.truth(boolean)` is available for an intentional constant true or
false:

```java
Condition.truth(true);  // 1 = 1
Condition.truth(false); // 1 = 0
```

The renderer also uses `1 = 0` for an empty membership predicate.

## Ordering, projections, and aliases

Every expression can be ordered:

```java
Tasks.ID.asc()
Tasks.ID.desc()
```

Expressions can be aliased for result labels:

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID, Tasks.TITLE.as("displayName"));
```

An alias is a projection label, not a new expression that can be referenced in
the same SQL statement's `WHERE` or `ORDER BY`.

`Select.innerJoin(...)`, `leftJoin(...)`, `rightJoin(...)`, and `fullJoin(...)`
are the join builders in the API. Database acceptance of `FULL JOIN` varies.
Table aliases must be created with
`Table.as(...)`, and joined columns must be rebound:

```java
Table taskAlias = Tasks.TABLE.as("t2");
Column<Long> aliasId = taskAlias.column(Tasks.ID);

Select query = Select.from(Tasks.TABLE)
        .innerJoin(taskAlias, Tasks.ID.eq(aliasId))
        .select(Tasks.ID, aliasId.as("linkedId"));
```

## Conflict expressions

`Column<T>.excluded()` produces `Excluded<T>`, which is valid only while
rendering a conflict update:

```java
ConflictUpdate update = ConflictUpdate.target(Tasks.ID)
        .set(Tasks.TITLE, Tasks.TITLE.excluded());
```

PostgreSQL and SQLite render `excluded."column"`. MySQL renders
`VALUES(column)` for `ON DUPLICATE KEY UPDATE`.

Using `excluded()` in an ordinary insert, update, or projection is invalid.

## Bind behavior

Literal values become `Bind<T>` records in SQL order. The bind carries the
value, Java type, Drizzql `SqlType`, and source expression. Query-loggers can
inspect the ordered metadata, but bind values may contain sensitive data.

Comparison and assignment type checks use the column's Java type. This is why
assigning a string to a `ComparableColumn<Long>` fails Java compilation in the
typed builders.
