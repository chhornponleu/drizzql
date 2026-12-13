---
layout: docs
title: Statement and bind budgets
description: Understand relation statement counts, key splitting, and bind limits.
permalink: /relations/statement-and-bind-budgets/
status: supported
toc: true
---

## Statement budget

Every relation graph starts with one root select, followed by one requested
edge batch at each graph level:

| Requested graph | Root + relation selects |
|---|---:|
| roots with no matches | 1 |
| project -> tasks | 2 |
| project -> tasks -> assignee | 3 |
| same graph plus project -> members | 4 |

The loader deduplicates full source keys. If the root page is empty, it does
not issue child selects. If 50 project roots point to the same assignee through
50 tasks, the assignee edge still batches the one distinct user key.

## Key and bind splitting

The default capacity is the dialect bind limit. The lower-level loader can
use a smaller explicit budget:

```java
RelationOptions options = RelationOptions.bindBudget(21);

RelatedRows<Project, Task> related = loader.load(
        Schema.Projects.TASKS,
        projects,
        project -> RowKey.of(project.tenantId(), project.id()),
        childQuery,
        Task.class,
        options);
```

For a key with arity `A`, fixed child-query binds `F`, and effective budget
`B`:

```text
keys per statement = floor((B - F) / A)
```

`B` is the smaller of the configured budget and the dialect limit. Filters,
including child `where` conditions and join predicates, reserve their bind
slots first. A single composite key must fit, otherwise loading fails.

## Composite-key example

With:

- 11 distinct project keys;
- key arity 2;
- 1 fixed child filter bind;
- budget 21;

the child edge splits at `floor((21 - 1) / 2) = 10` keys:

```text
root select:   1 statement
task selects:  2 statements
total:         3 statements
```

The same calculation is performed in terms of full `(tenant_id, project_id)`
pairs; a batch is never allowed to mix a tenant from one key with the id from
another.

## Ordering across batches

Child `orderBy(...)` remains on every generated select. A parent key appears
in exactly one batch, so its children preserve the query order. Add a unique
tie-breaker when child order matters.

Repository relation descriptors use the dialect's default bind capacity. Use
`RelationLoader.load(...)` with `RelationOptions` when the application needs a
smaller custom cap.
