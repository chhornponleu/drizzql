---
layout: docs
title: Errors
description: Reference for Drizzql database, mapping, dialect, validation, logger, transaction, and schema-tool failures.
permalink: /reference/errors/
status: supported
toc: true
---

## Support boundary

- **Supported:** public `DataAccessException`, `MappingException`, and `UnsupportedDialectFeatureException` failure categories plus documented argument/state validation.
- **Limited:** raw `SQLException` details remain available as causes or suppressed exceptions; no error-code translation layer is provided.
- **Unsupported:** treating exceptions from a logger, mapper, or user transaction callback as automatically reversible database failures.

## Error types

| Type | Meaning |
|---|---|
| `DataAccessException` | JDBC connection, SQL execution, generated-key, cleanup, or general Drizzql access failure |
| `MappingException` | `DataAccessException` subclass for row-shape and value-mapping failures |
| `UnsupportedDialectFeatureException` | Renderer rejected a feature unsupported by the selected dialect |
| `IllegalArgumentException` | Invalid value, shape, type, key, alias, budget, option, or repository mapping |
| `IllegalStateException` | Invalid builder state, missing required query part, invalid transaction handle, or unsupported savepoint path |
| `UnsupportedOperationException` | JDBC driver reports that savepoints are unsupported |
| `SQLException` | Used by `ConnectionManager`, codecs, and `drizzql-kit` metadata/plan APIs |

## Database access

SQLException failures during statement preparation, binding, execution, result
fetching, or close are wrapped in `DataAccessException` with the operation and
rendered SQL in the message. The original driver exception is the cause.

Acquisition and release failures are also `DataAccessException`:

- `Cannot acquire a JDBC connection`;
- `Cannot release connection`;
- transaction cleanup and restore messages.

Drizzql does not translate database-specific SQLState values into a portable
constraint hierarchy.

## Mapping

`MappingException` is used for:

- a result whose column count does not equal the projection count;
- duplicate or missing record labels;
- a missing record component;
- a result label requested with the wrong typed class;
- SQL `NULL` mapped to a primitive Java value;
- failure to construct a record or JavaBean.

Repository model construction can fail earlier with `IllegalArgumentException`
or `MappingException` for unmatched columns/properties, unknown ignored
properties, missing keys, a missing bean no-argument constructor, or an
unwritable bean property.

## Rendering and validation

Representative validation errors:

| Condition | Common exception |
|---|---|
| SELECT has no projection | `IllegalStateException` |
| UPDATE or DELETE lacks `WHERE` | `IllegalStateException` |
| OFFSET lacks LIMIT | `IllegalStateException` |
| Column/expression is bound to another table identity | `IllegalStateException` |
| `eq(null)` or `notEq(null)` | `IllegalArgumentException` |
| Multi-row insert columns differ or are reordered | `IllegalArgumentException` |
| Batch requests `RETURNING` or a generated key | `IllegalArgumentException` |
| MySQL requests returned rows | `UnsupportedDialectFeatureException` |
| PostgreSQL conflict update omits a target | `UnsupportedDialectFeatureException` |
| Generated key is combined with a multi-row insert or conflict | `IllegalArgumentException` or `UnsupportedDialectFeatureException` |

Most of these are raised during query construction or `render(...)`, before
JDBC writes.

## Transactions and cleanup

An unchecked callback exception is rethrown unchanged. A checked callback
exception is wrapped in `DataAccessException`.

When a transaction fails, Drizzql attempts rollback. If rollback fails, the
rollback error is suppressed on the original failure. Statement-close,
connection-state-restore, and release failures follow the same rule: preserve
the primary error and attach cleanup failures as suppressed.

If cleanup fails with no earlier error, cleanup produces
`DataAccessException`.

The transaction handle is invalid after the callback. Using it again throws
`IllegalStateException`.

Nested transactions check JDBC savepoint support before invoking the nested
body. If savepoints are unsupported, the nested body is not run and
`UnsupportedOperationException` is thrown.

## Query logger failures

A pre-execution logger failure prevents the current statement from executing.
Inside an explicit transaction, it can cause rollback.

A completion logger failure propagates after the operation. For a successful
standalone write, the operation may already be durable. For a transaction
callback, that logger exception can cause the outer transaction to roll back.

When JDBC/mapping already failed, a logger failure is suppressed on the
original exception.

## Schema Kit failures

`SchemaKit.generate()` and `check()` can throw `SQLException` while reading JDBC
metadata. `SchemaKitCli` additionally throws:

- `IllegalArgumentException` for invalid commands/options, missing values, or
  an unknown dialect/provider;
- `IllegalStateException` when generation has review items or drift is found;
- reflection/access exceptions while loading the provider.

The command-line tool does not apply generated SQL.

See [troubleshooting](troubleshooting.md) for practical diagnostic steps.
