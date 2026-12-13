---
layout: docs
title: Projections and joins
description: Project repository queries and join typed table references.
permalink: /repositories/projections-and-joins/
status: supported
toc: true
---

## Project into a record

A repository select can project a smaller result and map it with the standard
record mapper:

```java
public record TaskSummary(long id, String title, String assigneeName) {}

Table assignee = Schema.Users.TABLE.as("assignee");
Column<String> assigneeTenant =
        assignee.column(Schema.Users.TENANT_ID);
Column<Long> assigneeId =
        assignee.column(Schema.Users.ID);
Column<String> assigneeName =
        assignee.column(Schema.Users.NAME);

List<TaskSummary> rows = tasks.select()
        .innerJoin(assignee,
                Schema.Tasks.TENANT_ID.eq(assigneeTenant)
                        .and(Schema.Tasks.ASSIGNEE_ID.eq(assigneeId)))
        .select(
                Schema.Tasks.ID.as("id"),
                Schema.Tasks.TITLE.as("title"),
                assigneeName.as("assigneeName"))
        .where(Schema.Tasks.TENANT_ID.eq("acme"))
        .orderBy(Schema.Tasks.ID.asc())
        .list(TaskSummary.class);
```

```sql
SELECT "tasks"."id" AS "id",
       "tasks"."title" AS "title",
       "assignee"."name" AS "assigneeName"
FROM "tasks"
INNER JOIN "users" AS "assignee"
  ON ("tasks"."tenant_id" = "assignee"."tenant_id"
  AND "tasks"."assignee_id" = "assignee"."id")
WHERE "tasks"."tenant_id" = ?
ORDER BY "tasks"."id" ASC
```

Binds: `["acme"]`

Aliases in the projection must match record component names.

## Join forms

`RepositorySelect` exposes these table joins:

```java
tasks.select().innerJoin(table, on);
tasks.select().leftJoin(table, on);
tasks.select().rightJoin(table, on);
tasks.select().fullJoin(table, on);
```

Use a `leftJoin` when the joined row can be absent and make nullable projected
components boxed or reference typed. `fullJoin` emits `FULL JOIN`; use it only
where the target database supports that syntax. MySQL 8.4 does not.

`rightJoin` is supported as a typed builder. Projection and mapper nullability
must reflect which side can be absent.

Joined repository queries do not merge values into the entity and do not
deduplicate rows. Use an explicit projection plus `list(Class)`, or use a
relation graph when the result is parent-and-child shaped. `DISTINCT`,
aggregates, group-by, having, subqueries, and set operations are not available.
