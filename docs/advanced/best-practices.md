---
layout: docs
title: Best practices
description: Recommended repository, transaction, relation, mapping, extension, and migration patterns for Drizzql.
permalink: /advanced/best-practices/
status: supported
toc: true
---

## Support boundary

- **Supported:** repositories as concrete subclasses, immutable query objects, explicit transactions, and relation graphs requested by the caller.
- **Limited:** Java's type system validates column/value shapes, but it cannot validate database constraints or application authorization.
- **Unsupported:** ORM tracking, lazy loading, cascade persistence, interface-based repositories, and implicit migration application.

## Own database shapes in focused types

Keep schema declarations as small ordinary Java classes and expose their table,
column, key, and relationship references. Use a concrete subclass of
`DrizzqlRepository<T>` for one entity/table mapping:

```java
final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}
```

The generic argument is resolved from the direct superclass declaration. Use
`RepositoryMapping<T>` when names, generated/default metadata, or ignored
view-only properties need explicit configuration.

Spring's `@Repository` annotation is optional outside Spring proxy behavior and
does not turn a Java interface into a Drizzql repository.

## Keep writes guarded

Criteria update and delete builders require `where(...)` at the terminal.
Entity update and delete derive the complete primary key from the mapped
entity, including composite-key order.

Prefer a key or typed domain predicate to a broad administrative string. Keep
business authorization in a service or policy boundary; SQL conditions alone
are not authorization.

## Treat generated/default fields explicitly

Mark generated columns and database-default columns in the `Table`:

- generated columns are omitted from repository inserts unless
  `includeGenerated(...)` is called;
- null defaulted values are omitted;
- non-null defaulted values are sent explicitly;
- generated values are not copied into the input object;
- `returning()` constructs a new entity;
- `generatedKey()` is the separate single-row MySQL-compatible path.

Do not assume `0`, `null`, or an empty value is the generated database key.

## Map records and beans deliberately

Records are concise and support record-class mapping in query objects.
JavaBeans require a no-argument constructor plus usable getters and setters.
The repository model validates all columns and entity properties at
construction, so mismatches fail early.

Use projection aliases that match record component or bean property names.
Primitive target properties cannot accept SQL `NULL`.

## Reuse transaction scopes

Use one explicit transaction callback for work that must commit together:

```java
db.transaction(tx -> {
    Task task = tasks.using(tx).insert(newTask).returning();
    notes.using(tx).insert(new Note(null, task.id(), "created")).execute();
    return task;
});
```

Keep `Transaction` and `using(...)` handles inside the callback. Repeated
statement shapes can use the transaction-scoped prepared-statement cache.

In Spring, an enclosing `@Transactional` method can contain repository and
`JdbcTemplate` calls that share the same managed connection. Do not add an
unnecessary Drizzql transaction around every repository method.

## Page roots, then load requested relations

Use relation descriptors for the graph the response actually needs. Root
pagination should use deterministic ordering, and relation child queries should
retain every key field needed to assemble the graph.

For a stable multi-statement snapshot, run the graph inside a transaction with
the application's required isolation. A shared connection does not itself
change isolation semantics.

Relations return `RelationResult`; application code assembles response models.
They do not mutate roots or add lazy fields.

## Add observability without leaking data

Log query SQL and timings deliberately. Bind values can contain secrets and
personal data, and logger callbacks run synchronously. Prefer metadata and
duration in routine application logs, with controlled bind capture for a
specific diagnostic environment.

## Review extension contracts

Custom codecs must match Java type, `SqlType`, and dialect and round-trip
values symmetrically. Custom connection managers must close or return exactly
the acquired connection.

Make both extensions thread-safe before sharing a `Drizzql` instance.

## Treat schema generation as a review aid

Build a `SchemaDefinition` from the same tables and keys used by queries.
Generate plans against a disposable baseline schema, inspect every review item,
and commit migration SQL through Flyway or another migration runner.

Schema generation is not migration execution. Drift checking is read-only and
does not validate migration history, checksums, data survival, defaults, or
identity-generation behavior.

See [repository terminals](../reference/repository-terminals.md) and
[common pitfalls](common-pitfalls.md).
