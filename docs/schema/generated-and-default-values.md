---
layout: docs
title: Generated and default values
description: Mark values supplied by the database and control whether repository inserts omit or return them.
permalink: /schema/generated-and-default-values/
status: supported
toc: true
---

Generated and defaulted metadata tells repository inserts whether an entity
value should be omitted. It does not define an identity sequence, SQL
expression, or database default.

## Generated columns

In the canonical tenant schema, task identifiers are generated:

```java
id = generatedBigintColumn("id");
key = primaryKey(tenantId, id);
```

`generatedBigintColumn(...)` is equivalent to marking a `BIGINT` column
generated. For a non-bigint type, `markGenerated(column)` can add the marker.

A repository insert always omits generated columns:

```java
ProjectGraph.Task created = tasks.insert(new ProjectGraph.Task(
                "acme", 0, 42L, null, "Publish the guide"))
        .returning();
```

The entity's placeholder `0` is not sent. The returned task contains the
generated database value on PostgreSQL or SQLite.

Generated SQL has no `id` assignment:

```sql
INSERT INTO "tasks" (
  "tenant_id", "project_id", "assignee_id", "title"
) VALUES (?, ?, ?, ?)
RETURNING "tenant_id", "id", "project_id", "assignee_id", "title"
```

Use an explicit operation for a MySQL 8.4 insertion:

```java
long id = tasks.insert(new ProjectGraph.Task(
                "acme", 0, 42L, null, "Publish the guide"))
        .generatedKey();
```

`.generatedKey()` requires exactly one generated primary-key column when no
column is passed. Alternatively, pass a configured generated column:

```java
long id = tasks.insert(entity)
        .generatedKey(Schema.Tasks.ID);
```

Generated-key retrieval supports one inserted row only. It cannot be combined
with a conflict update or `RETURNING`.

To deliberately supply the generated value, use `.includeGenerated(...)`.
The mapped entity property must contain a non-null value of the correct type:

```java
tasks.insert(new ProjectGraph.Task(
                "acme", 9001L, 42L, null, "Imported task"))
        .includeGenerated(Schema.Tasks.ID)
        .execute();
```

## Defaulted columns

Mark an omission candidate with either the timestamp helper or generic marker:

```java
private final Column<Instant> createdAt;

createdAt = defaultedTimestampColumn("created_at");
// Equivalent metadata for another supported column type:
// createdAt = markDefaulted(timestampColumn("created_at", false));
```

The canonical tenant schema does not contain a defaulted column. The snippet
shows a supported extension, not an extra canonical field.

Defaulted columns differ from generated columns:

- generated values are always omitted;
- defaulted values are omitted only when the entity property reads as `null`;
- a non-null defaulted value is included explicitly.

Consequently, a primitive property cannot request omission. A primitive
`boolean false` is boxed as `Boolean.FALSE`, which is non-null and is inserted.
Use a boxed nullable property when `null` means "let the database default".

The Java metadata contains no default expression. The migration must create
the actual `DEFAULT`, and the database evaluates it.

## Returning rows

For PostgreSQL and SQLite, `.returning()` selects the complete repository
mapping after an insert. MySQL 8.4 does not support `RETURNING` in Drizzql, and
its request fails during rendering before the write.

Generated/default metadata does not provide an automatic fallback select after
the insert, even on engines without returned rows. It also does not update the
input record in place.

Next: [Aliases and self joins](aliases-and-self-joins.md).

