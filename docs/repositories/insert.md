---
layout: docs
title: Insert
description: Insert repository entities and read generated or returned values.
permalink: /repositories/insert/
status: supported
toc: true
---

## Insert one entity

Generated columns are omitted. Null values for defaulted columns are also
omitted; a non-null defaulted value is bound explicitly.

```java
Task incoming = new Task(
        "acme", 0L, 41L, null, "Write docs");

int changed = tasks.insert(incoming).execute();
```

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title"
) VALUES (?, ?, ?, ?)
```

Binds: `["acme", 41L, null, "Write docs"]`

Result: `changed = 1`

The insert terminal does not mutate `incoming`. Records remain immutable, and
Beans are read only to build the query.

## Return a fresh entity

PostgreSQL and SQLite can return the complete persisted row:

```java
Task created = tasks.insert(incoming).returning();
```

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title"
) VALUES (?, ?, ?, ?)
RETURNING "tenant_id", "id", "project_id", "assignee_id", "title"
```

Binds: `["acme", 41L, null, "Write docs"]`

Result: `Task[tenantId=acme, id=100, projectId=41, assigneeId=null, ...]`

`returning()` creates a fresh entity and requires exactly one returned row.
MySQL 8.4 does not support `RETURNING`; use an affected-row count or a generated
key instead.

## Read a generated key on MySQL

```java
long taskId = tasks.insert(incoming).generatedKey();
```

The generated-key terminal uses JDBC key metadata and is supported only for a
single inserted row without a conflict clause. It also requires exactly one
generated primary-key column.

```sql
INSERT INTO `tasks` (
  `tenant_id`, `project_id`, `assignee_id`, `title`
) VALUES (?, ?, ?, ?)
```

Result: `taskId = 100`

The generated value is not copied into `incoming`. To insert an
application-owned generated column, use
`includeGenerated(Schema.Tasks.ID)` on the single-row builder.
