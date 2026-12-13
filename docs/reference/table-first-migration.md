---
layout: docs
title: Table-first migration
description: Migrate from removed table-first Drizzql entry points to repositories or explicit query objects.
permalink: /reference/table-first-migration/
status: unsupported
toc: true
---

## Support boundary

- **Supported:** repository builders and explicit `Select`, `Insert`, `Update`, and `Delete` query objects.
- **Limited:** migration is source-mechanical for simple CRUD; complex service semantics still require deliberate refactoring.
- **Unsupported:** old `db.select(table)`, `db.insert(table)`, `db.update(table)`, and `db.delete(table)` wrappers are not in the current core API.

This page describes application-code migration. It is not a schema migration
tool. Schema changes belong to the `drizzql-kit` and external migration-runner
workflow.

## Current API shape

The current compile-time test rejects the old call:

```java
db.select(Tasks.TABLE)
```

Use one of two explicit paths:

1. a concrete `DrizzqlRepository<T>` for entity-owned CRUD; or
2. a query object plus a `Drizzql` execution method for advanced statements.

## Mapping table

| Old shape | Repository shape | Query-object shape |
|---|---|---|
| `db.select(table)...list(...)` | `repository.select()...list()` | `db.select(Select.from(table)..., mapper)` |
| `db.insert(table)...execute()` | `repository.insert(entity).execute()` | `db.insert(Insert.into(table)...)` |
| `db.insert(table)...returning(...)` | `repository.insert(entity).returning()` | `db.insertReturning(Insert...returning(...), mapper)` |
| `db.update(table)...where(...)` | `repository.update()...where(...).execute()` | `db.update(Update.table(table)...where(...))` |
| `db.delete(table)...where(...)` | `repository.delete()...where(...).execute()` | `db.delete(Delete.from(table).where(...))` |

The table-first wrappers are not compatibility shims. Do not import a removed
wrapper class and do not attempt to recover one through casting.

## Prefer a repository for one-table entities

Before:

```java
// Old table-first code, no longer valid:
db.update(table)
        .set(...)
        .where(...)
        .execute();
```

After, with an ordinary concrete repository:

```java
final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}

int count = tasks.update()
        .set(Tasks.TITLE, title)
        .where(Tasks.ID.eq(id))
        .execute();
```

Repositories do not have an implicit `save(...)` terminal. Choose insert or
update, and choose `execute`, `returning`, or the applicable generated-key
operation.

## Use query objects outside one entity table

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID, Tasks.TITLE)
        .where(Tasks.TITLE.like("release%"));

List<TaskSummary> rows = db.select(query, TaskSummary.class);
```

The `Class<T>` overload maps a record. For a custom shape, pass a
`RowMapper<T>`.

An advanced query update is explicit:

```java
int changed = db.update(
        Update.table(Tasks.TABLE)
                .set(Tasks.TITLE, title)
                .where(Tasks.ID.eq(id)));
```

A delete always requires the query object's explicit `where(...)`.

## Returned rows and generated keys

Old `returning(...)` table chains become one of:

```java
repository.insert(entity).returning()
```

or:

```java
db.insertReturning(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, title)
                .returning(Tasks.ID, Tasks.TITLE),
        TaskSummary.class);
```

`RETURNING` is unsupported on the MySQL 8.4 profile. For a single identity
insert:

```java
long id = db.insertGeneratedKey(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, title)
                .generatedKey(Tasks.ID),
        Tasks.ID);
```

## Transactions

Old code should not acquire connections or run multi-step operations in
independent terminals when atomicity is required. Scope repository work:

```java
db.transaction(tx -> {
    Task created = tasks.using(tx).insert(incoming).returning();
    notes.using(tx).insert(noteFor(created)).execute();
    return created;
});
```

In Spring, prefer an enclosing `@Transactional` service and the normal
repository methods. The starter's `Drizzql` bean participates through
`DataSourceUtils`.

## Migration checklist

1. Replace table-first wrappers with a concrete repository or immutable query.
2. Add/verify the table's declared primary key.
3. Validate record or bean property mapping.
4. Mark generated/default columns where repository insertion relies on them.
5. Replace unchecked row access with typed `row.get(column)`, a record mapper,
   or a custom `RowMapper`.
6. Select the dialect-specific returned-row or generated-key terminal.
7. Add an explicit transaction around multi-step writes.
8. Run compile-time, unit, and pinned compatibility tests.

Do not introduce interface repositories, ORM tracking, cascades, automatic
schema application, raw builder fragments, or unsupported aggregate/grouping
syntax while migrating.

See [repository terminals](repository-terminals.md) and [CLI](cli.md) for the
separate schema-generation workflow.
