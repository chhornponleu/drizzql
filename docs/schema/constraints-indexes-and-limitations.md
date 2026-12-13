---
layout: docs
title: Constraints, indexes, and limitations
description: Separate core table metadata from physical constraints, migration assistance, and unsupported schema features.
permalink: /schema/constraints-indexes-and-limitations/
status: supported
toc: true
---

The core table DSL describes data access. Versioned database DDL enforces the
physical contract. Keep those two sources synchronized, but do not expect the
column declaration to create schema.

## Core table constraints

`Table` directly records:

- ordered physical columns;
- per-column Java type, `SqlType`, and nullability;
- generated/defaulted markers;
- one ordered primary key.

It does not define check constraints, uniqueness outside the primary key,
index definitions, foreign-key delete actions, length or precision metadata,
collations, partial indexes, or SQL default expressions.

## Foreign keys and indexes with `drizzql-kit`

The optional kit adds a `SchemaDefinition` that refers to the same table
objects. The canonical tenant definition can include:

```java
SchemaDefinition schema = SchemaDefinition.builder()
        .table(Schema.Projects.TABLE)
        .table(Schema.Users.TABLE)
        .table(Schema.Tasks.TABLE)
        .table(Schema.ProjectMembers.TABLE)
        .foreignKey(new ForeignKey(
                Schema.Tasks.PROJECT_KEY,
                Schema.Projects.KEY))
        .foreignKey(new ForeignKey(
                Schema.Tasks.ASSIGNEE_KEY,
                Schema.Users.KEY))
        .foreignKey(new ForeignKey(
                Schema.ProjectMembers.PROJECT_KEY,
                Schema.Projects.KEY))
        .foreignKey(new ForeignKey(
                Schema.ProjectMembers.USER_KEY,
                Schema.Users.KEY))
        .index(
                "tasks_project_lookup",
                Schema.Tasks.TABLE,
                false,
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.PROJECT_ID)
        .index(
                "tasks_assignee_lookup",
                Schema.Tasks.TABLE,
                false,
                Schema.Tasks.TENANT_ID,
                Schema.Tasks.ASSIGNEE_ID)
        .index(
                "project_members_lookup",
                Schema.ProjectMembers.TABLE,
                false,
                Schema.ProjectMembers.TENANT_ID,
                Schema.ProjectMembers.PROJECT_ID)
        .build();
```

The third argument to `index(...)` is `unique`. Passing `true` represents a
unique index; it is still physical schema behavior, not a repository rule.
Every foreign key and index must use a table already registered in the
builder.

## Generation and review boundary

The kit can generate create-table, nullable-column-addition, and create-index
statements, and it reports review items for ambiguous or destructive changes.
The checker reads metadata without applying a migration.

Current generation does not turn generated/default markers into database DDL.
It does not model `ON DELETE`, `ON UPDATE`, check expressions, partial indexes,
precision/scale, default expressions, rename intent, or migration history.
Add, review, and apply those details with committed migrations.

Changing primary keys, foreign keys, types, or populated non-null columns is a
reviewed operation rather than something to let a generator guess.

> **Physical-key detail:** the canonical Java task key is
> `(tenant_id, id)`. The PostgreSQL demo migration declares that composite key.
> Its SQLite migration uses `id INTEGER PRIMARY KEY AUTOINCREMENT`, which lets
> SQLite generate the identifier but does not physically declare the same
> composite key. Repository conditions still use both tenant and identifier.
> Treat this as a dialect-specific migration decision and validate schema-drift
> expectations before adopting it.

## Query-model limits

The schema and query layers intentionally do not provide:

- raw SQL or arbitrary expression fragments;
- column length or decimal precision declarations;
- `decimalColumn(...)` or other unimplemented helper factories;
- aggregate, window, grouping, `DISTINCT`, CTE, subquery, union, or
  set-operation builders;
- automatic index hints, lock hints, or vendor-specific clauses;
- optimistic locking or schema-wide transaction ownership.

`UPDATE` and `DELETE` require an explicit condition. Repositories are concrete
classes over records/JavaBeans; there are no interface repositories, proxy
finder methods, entity tracking, or automatic flush.

## Keep migrations authoritative

A practical deployment keeps this loop:

1. Update Java table and key metadata.
2. Update the migration with all physical constraints and defaults.
3. Apply the migration to a test database.
4. Run Drizzql compatibility and repository tests.
5. Use the kit's read-only checker where appropriate.
6. Review the live schema before production rollout.

For the table shape and supported Java types, return to
[Tables and columns](tables-and-columns.md) and [Data types](data-types.md).

