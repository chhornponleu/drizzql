---
layout: docs
title: Common pitfalls
description: Avoid common rendering, mapping, transaction, dialect, relation, codec, and migration mistakes in Drizzql.
permalink: /advanced/common-pitfalls/
status: supported
toc: true
---

## Support boundary

- **Supported:** explicit diagnostics and examples for the current Drizzql API.
- **Limited:** a compile-time column/value check cannot replace runtime mapping, database, or transaction validation.
- **Unsupported:** ORM behavior and SQL-builder constructs outside the typed query-object surface.

## Builder and SQL pitfalls

| Pitfall | Result | Fix |
|---|---|---|
| Start `Select.from(table)` without projections | Render throws because a SELECT needs at least one expression | Call `.select(...)`, or use repository `.list()` to add the mapped columns |
| Call `.eq(null)` or `.notEq(null)` | Throws `IllegalArgumentException` | Use `.isNull()` or `.isNotNull()` |
| Call `offset(...)` without `limit(...)` | Render fails | Add a limit, even when the application only wanted an offset |
| Use an alias's original column in a query | The renderer sees an unbound table reference | Rebind with `alias.column(originalColumn)` |
| Bind an alias table more than once | Render rejects the duplicate table reference | Use distinct aliases and one reference per bound occurrence |
| Expect an empty `IN` to match all rows | It renders a false condition | Treat the empty application list as an intentional no-results branch |

The typed compiler checks ordinary Java value shapes. It does not invent
SQL fragments or accept arbitrary strings as expressions.

## Mutation pitfalls

Criteria updates and deletes require a `where(...)` call before their terminal
is invoked. A truthy condition does not make an unguarded builder safe by
itself.

Batch writes are not automatically transactional. A multi-row insert creates
one statement; a JDBC batch can execute multiple statements and return an
ordered count array. Add an explicit transaction when the whole chunk must be
atomic.

`insertAll(...)` requires the same included columns in the same order. If
generated/default omission differs by row, use `insertBatch(...)`.

Generated-key and returned-row requests cannot be combined with a JDBC batch.

## Returning and generated values

PostgreSQL and SQLite support `RETURNING` in the current dialect profiles.
MySQL 8.4 does not. A returning request on MySQL fails before the write.

```java
long id = tasks.insert(incoming).generatedKey();
```

Generated keys are single-insert, single-key operations. Repository
`generatedKey()` also requires exactly one generated primary-key column.
Generated values are not copied into the submitted entity. Use a returned
entity or the key result.

## Mapping pitfalls

Record projection labels must match record component names. `display_name`
can be aliased to `displayName`. Duplicate result labels are ambiguous, missing
components fail mapping, and SQL `NULL` cannot map to a primitive component.

Repository JavaBeans need a no-argument constructor, readable getters, and
writable setters. Extra entity properties must be ignored or explicitly mapped.

Calling `list(Dto.class)` uses `Records.mapper(...)`; that target must be a
Java record. For a bean, provide the repository's complete entity mapping or
a custom `RowMapper`.

## Relation pitfalls

- Per-child pagination is rejected; page roots instead.
- A relation key with `null` contributes no lookup. The loader skips it.
- A many-to-one result that contains more than one target row fails assembly.
- A repeated descriptor can be ambiguous in `RelationResult`; use the returned
  edge handle when the same descriptor occurs more than once.
- Multi-statement relation graphs are not automatically a stable snapshot
  unless the caller supplies a transaction with the needed isolation.
- A graph never performs lazy loads after `fetch()`.

## Observability pitfalls

The pre-query logger runs before JDBC preparation. If it throws, the statement
is not executed.

The completion logger runs after the JDBC operation. If it throws after a
standalone write, the write may already have happened. A completion failure
does not imply rollback outside an active transaction.

Bind values may be sensitive. Do not enable broad bind logging in production
without redaction and access controls.

## Migration pitfalls

`SchemaKit.generate()` reads a schema and returns a plan; it does not apply the
SQL. `check()` is read-only. The command-line generator refuses to write SQL
when a plan contains review items.

Current generation is conservative. It does not guess renames, drops,
narrowing conversions, identity/default changes, or SQLite table rebuilds.
It does not validate Flyway migration history or checksums.

## Features that are not Drizzql semantics

Do not expect ORM dirty tracking, lazy loading, cascades, interface-generated
repositories, automatic schema application, aggregate/group-by/having
builders, subqueries, a raw SQL builder, or `DISTINCT` query syntax.

See [troubleshooting](../reference/troubleshooting.md) for symptom-oriented
diagnosis.
