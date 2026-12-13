---
layout: docs
title: Joins and aliases
description: Join bound tables and rebind columns through typed aliases.
permalink: /query-builder/joins-and-aliases/
status: supported
toc: true
---

## Join and alias a table

Alias the original table, then recover each column through `.column(...)`.

```java
Table assignee = Schema.Users.TABLE.as("assignee");
Column<String> assigneeTenant =
        assignee.column(Schema.Users.TENANT_ID);
Column<Long> assigneeId =
        assignee.column(Schema.Users.ID);
Column<String> assigneeName =
        assignee.column(Schema.Users.NAME);

Select query = Select.from(Schema.Tasks.TABLE)
        .innerJoin(assignee,
                Schema.Tasks.TENANT_ID.eq(assigneeTenant)
                        .and(Schema.Tasks.ASSIGNEE_ID.eq(assigneeId)))
        .select(
                Schema.Tasks.ID.as("taskId"),
                Schema.Tasks.TITLE.as("title"),
                assigneeName.as("assigneeName"))
        .where(Schema.Tasks.TENANT_ID.eq("acme"));
```

```sql
SELECT "tasks"."id" AS "taskId",
       "tasks"."title" AS "title",
       "assignee"."name" AS "assigneeName"
FROM "tasks"
INNER JOIN "users" AS "assignee"
  ON ("tasks"."tenant_id" = "assignee"."tenant_id"
  AND "tasks"."assignee_id" = "assignee"."id")
WHERE "tasks"."tenant_id" = ?
```

Binds: `["acme"]`

## Inner, left, and full joins

The query API exposes these shapes:

```java
Select.from(Schema.Tasks.TABLE)
        .innerJoin(table, on);

Select.from(Schema.Tasks.TABLE)
        .leftJoin(table, on);

Select.from(Schema.Tasks.TABLE)
        .rightJoin(table, on);

Select.from(Schema.Tasks.TABLE)
        .fullJoin(table, on);
```

`fullJoin` emits database syntax and is useful on PostgreSQL and SQLite
versions that support `FULL JOIN`. MySQL 8.4 does not implement it. Projection
mapping must account for SQL `NULL` on the nullable side.

`rightJoin` renders `RIGHT JOIN`; `fullJoin` renders `FULL JOIN`. Check the
selected engine's feature matrix when choosing a full join.

## Binding rules

Every projected column and every column in `ON` or `WHERE` must belong to a
table already bound by `from` or a join. Using an unrelated alias is rejected at
render time. An original table cannot be bound twice with the same reference;
create a distinct alias for a self join.

```java
Table creator = Schema.Users.TABLE.as("creator");
Column<Long> creatorId = creator.column(Schema.Users.ID);

Condition on = Schema.Tasks.ASSIGNEE_ID.eq(creatorId);
```

Joins do not imply deduplication or object graph assembly. Use relation
descriptors when one parent should collect many typed children.
