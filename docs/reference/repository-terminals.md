---
layout: docs
title: Repository terminals
description: Reference for repository builder terminals, result cardinality, batches, returned rows, generated keys, and relations.
permalink: /reference/repository-terminals/
status: supported
toc: true
---

## Support boundary

- **Supported:** explicit terminal methods on concrete repository subclasses and transaction-scoped repository sessions.
- **Limited:** terminals reflect dialect capabilities and query shape; a batch is not itself a transaction.
- **Unsupported:** lazy repository operations, interface-generated repositories, implicit save methods, dirty tracking, cascades, or unit-of-work tracking.

## Select terminals

`repository.select()` returns `RepositorySelect<T>`.

| Terminal | Result |
|---|---|
| `list()` | `List<T>` using the repository entity mapping |
| `list(Class<R>)` | `List<R>` with `Records.mapper(Class)`; the target must be a record |
| `list(RowMapper<R>)` | `List<R>` with explicit row mapping |
| `first()` | `Optional<T>`; applies `.limit(1)` |
| `findByKey(...)` | `Optional<T>` for the exact ordered primary-key shape |

```java
List<Task> tasks = repository.select()
        .where(Tasks.TITLE.like("release%"))
        .orderBy(Tasks.ID.asc())
        .limit(50)
        .list();

Optional<Task> first = repository.select()
        .where(Tasks.ASSIGNEE_ID.eq(assigneeId))
        .first();
```

Calling `select(Class<R>)` is not a JavaBean mapper. Use `list()` for the
complete repository bean or record entity, or provide a custom
`RowMapper<R>`.

## Single insert terminals

`repository.insert(entity)` returns `RepositoryInsert<T>`.

| Terminal | Result | Notes |
|---|---|---|
| `execute()` | `int` affected-row count | Count-only path |
| `returning()` | One `T` | PostgreSQL/SQLite; expects exactly one returned row |
| `generatedKey()` | Generated key type | Requires exactly one generated primary-key column |
| `generatedKey(Column<K>)` | `K` | Column must be generated and belong to the table |

The repository omits generated values and null defaulted values before
constructing the insert. A non-null defaulted value remains explicit.

Returned rows construct a fresh entity. Generated values are not copied back
into the input object.

Conflict configuration methods are builder methods, not terminals:

- `onConflictDoNothing(...)`;
- `onConflictDoUpdate(...)`;
- `onDuplicateKeyUpdate(...)`;
- `includeGenerated(...)`.

## Multi-row insert terminals

`repository.insertAll(List<T>)` creates one multi-value SQL statement.

| Terminal | Result |
|---|---|
| `execute()` | `int` affected-row count |
| `returning()` | `List<T>` on PostgreSQL/SQLite |

All rows must have the same included columns in the same order. The
`insertAll` builder is rejected for an empty input and supports conflict
actions. It has no generated-key terminal.

`repository.insertBatch(List<T>)` returns ordered JDBC batch counts:

```java
int[] counts = repository.insertBatch(incoming).execute();
```

The batch permits different generated/default omission shapes. It does not
support returned rows or generated-key retrieval.

## Update terminals

Entity update:

```java
int count = repository.update(entity).execute();
T saved = repository.update(entity).returning();
```

The full entity update derives `WHERE` from the complete primary key and
assigns mapped non-key, non-generated columns. It does not perform dirty-field
tracking.

Criteria update:

```java
List<Task> changed = repository.update()
        .set(Tasks.TITLE, "Archived")
        .where(Tasks.ID.in(taskIds))
        .returning();
```

| Terminal | Result |
|---|---|
| `execute()` | `int` affected-row count |
| `returning()` | `List<T>` |

Both terminal methods require an explicit `where(...)`.

Full-entity batches return ordered counts:

```java
int[] counts = repository.updateBatch(changedEntities).execute();
```

## Delete terminals

Entity delete:

```java
int count = repository.delete(entity).execute();
T deleted = repository.delete(entity).returning();
```

Criteria delete:

```java
List<Task> deleted = repository.delete()
        .where(Tasks.ID.in(taskIds))
        .returning();
```

| Form | Terminal | Result |
|---|---|---|
| Entity | `execute()` | `int` |
| Entity | `returning()` | One `T` |
| Criteria | `execute()` | `int` |
| Criteria | `returning()` | `List<T>` |

Criteria delete requires `where(...)`.

## Relation terminal

Calling `with(...)` on `RepositorySelect<T>` returns a relation query. Its
terminal is:

```java
RelationResult<ProjectGraph.Project> graph = projects.select()
        .orderBy(Schema.Projects.ID.asc())
        .with(ProjectRelations.TASKS)
        .fetch();
```

`fetch()` returns root entities plus loaded edges. It does not mutate the
entities with collection fields or establish a lazy proxy.

## Transaction-scoped terminals

`repository.using(transaction)` returns a `RepositorySession<T>` with the same
builder and terminal set. It shares the caller's connection and codec/logger
configuration:

```java
db.transaction(tx -> {
    Task saved = tasks.using(tx).insert(incoming).returning();
    notes.using(tx).insert(noteFor(saved)).execute();
    return saved;
});
```

Do not retain the session or its terminal handles after the transaction
callback. The `Transaction` becomes invalid after the callback ends.

See [dialect capabilities](dialect-capabilities.md) for `RETURNING` support
and [errors](errors.md) for wrong-shape and cardinality failures.
