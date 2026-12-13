---
layout: docs
title: Errors and resource cleanup
description: Drizzql exception categories, transaction failure behavior, suppressed cleanup errors, and JDBC resource ownership.
permalink: /database-and-execution/errors-and-resource-cleanup/
status: supported
toc: true
---

Drizzql uses unchecked exceptions for its execution API and preserves the
original failure when cleanup reports additional errors.

## Exception categories

| Failure | Exception |
| --- | --- |
| Acquire, execute, commit-related JDBC failure, or release failure | `DataAccessException` |
| Record/bean/result conversion failure | `MappingException`, a `DataAccessException` |
| Unsupported dialect capability | `UnsupportedDialectFeatureException` |
| Invalid query shape, type, key, or mapping definition | `IllegalArgumentException` or `IllegalStateException` |
| Callback/runtime failure | Original runtime exception |
| JVM error from callback or mapper | Original error |

An SQL execution wrapper includes the operation label and rendered SQL in its
message, with the JDBC `SQLException` as its cause. A checked exception from a
transaction callback is wrapped because `transaction(...)` is unchecked.

Do not catch `SQLException` around an ordinary repository call; JDBC failures
have already been translated. At a custom `ConnectionManager` or `JdbcCodec`
boundary, use `SQLException` as required by the interface and let Drizzql
translate execution failures.

## Rendering is fail-fast

Query validation occurs before a statement is executed. Examples include:

- no projection in a raw select;
- update or delete without a `where(...)`;
- returning rows on MySQL 8.4;
- generated-key retrieval for multiple insert rows;
- combining generated-key retrieval and a conflict clause; and
- batch operations that request returned rows or generated keys.

Unsupported dialect features throw
`UnsupportedDialectFeatureException` rather than issuing JDBC SQL that the
engine will reject.

## Resource cleanup

For a standalone operation, Drizzql closes:

1. result sets;
2. prepared statements; and
3. the acquired connection through `ConnectionManager.release(...)`.

This applies to successful mapping, mapper failures, driver errors, and codec
exceptions. Transaction operations defer statement closure to the transaction's
end, including evicted cached statements.

If an operation fails and release also fails, release is attached as a
suppressed exception. If release fails after an otherwise successful operation,
Drizzql throws a new `DataAccessException`.

## Transaction cleanup

When an owned transaction fails, Drizzql attempts rollback and adds a rollback
failure as suppressed. It then closes cached statements, restores `autoCommit`
when Drizzql changed it, and releases the connection.

Nested transactions use a savepoint. A nested failure attempts both rollback to
the savepoint and savepoint release; cleanup errors remain suppressed on the
nested failure. If the driver cannot create savepoints, the nested callback is
not invoked.

Do not manually close or commit the transaction's connection. Return values, not
borrowed JDBC resources, across the callback boundary.

## Logger failures need special attention

The pre-execution `QueryLogger.log(...)` callback runs before statement
preparation. If it throws, the operation is not executed.

The completion callback runs after the JDBC action, so a successful standalone
write may already be durable when the callback throws. Inside an owned
transaction, that exception normally causes rollback.

If the completion callback throws while a database or mapper failure already
exists, the logger error is attached as suppressed instead of replacing the
original failure. See [SQL logging and metrics](sql-logging-and-metrics.md).

## Operational recovery

For a failed schema migration, inspect the live schema before retrying. MySQL
DDL in particular can commit implicitly. Reconcile actual objects and Flyway
history with reviewed repair or baseline steps; do not assume Drizzql rolled
back DDL.
