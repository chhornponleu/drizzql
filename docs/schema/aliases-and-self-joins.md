---
layout: docs
title: Aliases and self joins
description: Give a table a distinct qualified identity and rebind columns before joins or projections.
permalink: /schema/aliases-and-self-joins/
status: supported
toc: true
---

`Table.as(...)` creates a new table identity for the same physical name. It is
used to join a table to itself or join the same table more than once. Do not
reuse original columns for the aliased side.

## Rebind every aliased column

The canonical task table can be paired with another task in the same project:

```java
Table candidate = Schema.Tasks.TABLE.as("candidate");
Column<String> candidateTenant =
        candidate.column(Schema.Tasks.TENANT_ID);
Column<Long> candidateProject =
        candidate.column(Schema.Tasks.PROJECT_ID);
Column<Long> candidateId =
        candidate.column(Schema.Tasks.ID);

Select pairs = Select.from(Schema.Tasks.TABLE)
        .innerJoin(
                candidate,
                Schema.Tasks.TENANT_ID.eq(candidateTenant)
                        .and(Schema.Tasks.PROJECT_ID.eq(candidateProject))
                        .and(Schema.Tasks.ID.lt(candidateId)))
        .select(
                Schema.Tasks.ID.as("taskId"),
                candidateId.as("candidateId"))
        .where(Schema.Tasks.TENANT_ID.eq("acme"));
```

`candidate.column(original)` is the generic rebind operation. It verifies that
the original column belongs to the same root table and returns the alias's
`Column<T>` object.

The SQL shape is:

```sql
SELECT "tasks"."id" AS "taskId",
       "candidate"."id" AS "candidateId"
FROM "tasks"
INNER JOIN "tasks" AS "candidate"
  ON (("tasks"."tenant_id" = "candidate"."tenant_id"
    AND "tasks"."project_id" = "candidate"."project_id")
    AND "tasks"."id" < "candidate"."id")
WHERE "tasks"."tenant_id" = ?
```

The only bind is the tenant `"acme"`. All three join comparisons use columns
rather than values.

## Why identity matters

The renderer binds exact table objects, not names. Reusing
`Schema.Tasks.ID` on the candidate side produces an unbound-table-reference
error because that column belongs to `Schema.Tasks.TABLE`, not `candidate`.
The same rule prevents accidental cross-table use in assignments and
conditions.

An alias copies column metadata, including generated/default markers and key
metadata. Alias a root table:

```java
Table first = Schema.Tasks.TABLE.as("first");
```

Alias of an alias is rejected. Create another alias from
`Schema.Tasks.TABLE` instead.

## Repository boundary

`RepositoryMapping` rejects aliases. A repository must remain attached to the
original `Schema.Tasks.TABLE` because its model maps entity properties to the
physical table's columns.

Aliases are available in repository flat joins as well as direct query
objects:

```java
record TaskPair(long id, long candidateId) {
}

Condition onCandidate =
        Schema.Tasks.TENANT_ID.eq(candidateTenant)
                .and(Schema.Tasks.PROJECT_ID.eq(candidateProject))
                .and(Schema.Tasks.ID.lt(candidateId));

List<TaskPair> pairs = tasks.select()
        .innerJoin(candidate, onCandidate)
        .select(
                Schema.Tasks.ID.as("id"),
                candidateId.as("candidateId"))
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .list(TaskPair.class);
```

The `TaskPair` components must match those projection labels.

## Join portability

`Select` exposes inner, left, right, and full joins with the same alias rules.
Actual right/full join support is database-specific and is not a dialect
capability rejected by the current renderer. Verify those forms against the
pinned database before using them; MySQL and SQLite do not provide a portable
full-join guarantee.

Next: [Constraints, indexes, and limitations](constraints-indexes-and-limitations.md).

