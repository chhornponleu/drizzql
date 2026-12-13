---
layout: docs
title: Transactions and savepoints
description: Use Drizzql-owned transactions, scoped repositories, nested savepoints, and Spring-managed transaction boundaries.
permalink: /database-and-execution/transactions-and-savepoints/
status: supported
toc: true
---

Standalone Drizzql operations borrow a connection one at a time. Group related
work in a transaction when commit, rollback, and a single connection matter.

## Owned transaction

```java
Task created = db.transaction(tx -> {
    Task task = tasks.using(tx).insert(input).returning();
    Task verified = new Task(
            task.tenantId(),
            task.id(),
            task.projectId(),
            task.assigneeId(),
            task.title() + " (verified)");
    tasks.using(tx).update(verified).execute();

    return verified;
});
```

`db.transaction(...)`:

1. acquires one connection;
2. turns `autoCommit` off when it is currently on;
3. creates a `JdbcTransaction`;
4. commits after the callback returns normally; or
5. rolls back when the callback or commit path throws;
6. closes transaction statements, restores changed `autoCommit` state, and
   releases the connection.

The callback return value is returned after commit. The transaction handle is
invalid once the callback ends; using it later throws
`IllegalStateException`.

`TransactionBody.inTransaction(...)` declares `throws Exception`. Runtime
exceptions and errors are rethrown; checked failures from application code are
wrapped in `DataAccessException`.

## Scope repositories

`tasks.using(tx)` returns a `RepositorySession`. It uses the transaction's
connection, codecs, prepared-statement cache, dialect, and logger while exposing
the repository operations:

```java
RepositorySession<Task> transactionalTasks = tasks.using(tx);
transactionalTasks.findByKey(id);
transactionalTasks.update()
        .set(Tasks.TITLE, "Updated")
        .where(Tasks.ID.eq(id))
        .execute();
```

Create the scoped view inside the callback and do not retain it afterward. Use
the scoped repository for every participating call; an unscoped repository
would borrow a separate connection.

## Nested transactions and savepoints

Inside a transaction, `tx.transaction(...)` uses one JDBC savepoint:

```java
db.transaction(outer -> {
    tasks.using(outer).insert(first).execute();

    try {
        outer.transaction(inner -> {
            tasks.using(inner).insert(second).execute();
            throw new IllegalStateException("roll back this part");
        });
    } catch (IllegalStateException expected) {
        // The savepoint was rolled back. The outer transaction can continue.
    }

    tasks.using(outer).insert(third).execute();
    return null;
});
```

On normal nested completion Drizzql releases the savepoint. On failure it rolls
back to and releases the savepoint, then rethrows the original failure.

If the driver reports no savepoint support, or `setSavepoint()` throws
`SQLFeatureNotSupportedException`, the nested body is not run and Drizzql throws
`UnsupportedOperationException`. A nested failure that escapes the outer
callback rolls back the whole outer transaction.

## Spring transactions

The starter's `SpringManagedDrizzql` replaces the owned transaction boundary
with `TransactionTemplate`. It uses the same Spring-bound connection as
`JdbcTemplate` and honors an enclosing `@Transactional` or
`TransactionTemplate` transaction.

```java
@Transactional
public Task createTask(CreateTask request) {
    Task task = tasks.insert(request.toTask()).returning();
    jdbc.update("INSERT INTO audit_log(message) VALUES (?)", "created");
    return task;
}
```

The auto-configured Drizzql repositories and `JdbcTemplate` must use the
selected `DataSource` and its `PlatformTransactionManager`. Do not call
`db.transaction(...)` around every Spring repository method; its default
propagation participates in the current transaction when one exists.

## Isolation and statement timing

Drizzql does not expose a transaction-isolation DSL. Configure the isolation
level through the driver, `DataSource`, Spring transaction metadata, or an
explicit JDBC integration.

Commit and rollback are outside individual `QueryMetrics`. A metric with
`success=true` means that JDBC operation completed; it does not prove that an
outer transaction later committed.
