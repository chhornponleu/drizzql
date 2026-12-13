---
layout: docs
title: Filters and operators
description: Compose typed conditions, comparisons, membership, and null tests.
permalink: /query-builder/filters-and-operators/
status: supported
toc: true
---

## Value and expression comparisons

Columns provide `eq`, `notEq`, and `in` for their Java type:

```java
Condition byKey =
        Schema.Tasks.TENANT_ID.eq("acme")
                .and(Schema.Tasks.ID.in(12L, 13L, 14L));

Condition joinOn =
        Schema.Tasks.TENANT_ID.eq(Schema.Users.TENANT_ID)
                .and(Schema.Tasks.ASSIGNEE_ID.eq(Schema.Users.ID));

Select joined = Select.from(Schema.Tasks.TABLE)
        .innerJoin(Schema.Users.TABLE, joinOn)
        .select(Schema.Tasks.ID, Schema.Users.NAME);
```

Do not compare to null with `eq(null)`; use:

```java
Condition missingAssignee = Schema.Tasks.ASSIGNEE_ID.isNull();
Condition assigned = Schema.Tasks.ASSIGNEE_ID.isNotNull();
```

`ComparableColumn<T>` adds `lt`, `lte`, `gt`, and `gte`:

```java
Condition recentRange =
        Schema.Tasks.ID.gte(100L)
                .and(Schema.Tasks.ID.lt(200L));
```

`StringColumn` additionally provides `like`. Drizzql binds the pattern; the
database still interprets `%` and `_` as pattern characters.

```java
Condition title = Schema.Tasks.TITLE.like("release%");
```

## Combine and negate

```java
Condition filter = byKey
        .and(title.or(Schema.Tasks.ASSIGNEE_ID.isNull()))
        .not();
```

The renderer adds parentheses around compound conditions. Use
`.andWhere(...)` on a `Select` or repository update when building an existing
condition in several steps.

```java
Select query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .andWhere(Schema.Tasks.PROJECT_ID.eq(41L));
```

## Membership edge cases

```java
Condition noTasks = Schema.Tasks.ID.in(List.of());
```

renders as:

```sql
SELECT "tasks"."id" FROM "tasks" WHERE 1 = 0
```

Binds: `[]`

Membership values are individually bound, so the query's bind count grows with
the collection. `Condition.truth(true)` and `Condition.truth(false)` are the
constant predicate alternatives.

The current DSL has no `notIn`, `between`, function calls, or arbitrary SQL
fragment. All operators are checked by the Java type and rendered as prepared
statement predicates.
