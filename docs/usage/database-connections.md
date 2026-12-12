---
layout: default
title: Database connections
permalink: /usage/database-connections/
---

# Database connections

## Standalone

Construct `Drizzql` from a JDBC `DataSource`:

```java
Drizzql db = new Drizzql(dataSource, Dialects.POSTGRESQL);
```

Each standalone `Drizzql` or repository terminal operation borrows one
connection and releases it after statements, result sets, and mapping finish.
SQL and mapper failures do not leak resources.

## Query logging

Logging is disabled by default. Supply a `QueryLogger` to opt in:

```java
QueryLogger queryLogger = (sql, binds) -> log.info("SQL: {}", sql);
Drizzql db = new Drizzql(dataSource, Dialects.SQLITE, queryLogger);
```

For timing and outcome, use a completion callback instead:

```java
QueryLogger queryLogger = QueryLogger.onCompletion(metrics ->
        log.info("SQL: {} [duration={} ms, success={}]",
                metrics.sql(), metrics.elapsedNanos() / 1_000_000.0, metrics.success()));
```

Elapsed time uses a monotonic clock and includes statement preparation,
binding, execution, result fetching, mapping, and statement/result-set closing.
It excludes rendering, connection acquisition, transaction commit or rollback,
and logger callbacks. Success means that operation completed without an error,
not that the surrounding transaction committed.

The original callback runs synchronously before JDBC preparation; it still
reports attempts only. Override `QueryLogger.completed(QueryMetrics)` to receive
both callbacks. Completion is reported for successful and failed operations,
including relation batches and nested transactions. Rendering failures, a
failed pre-query callback, and SQL run directly through JDBC or Flyway do not
produce completion events.

If the pre-query callback throws, the statement is not executed. If the
completion callback throws, the exception propagates, but the statement may
already have executed or committed; on a failed operation, the logger error is
attached as suppressed instead of replacing the original error. Make loggers
thread-safe if the database is shared by threads.

The ordered `binds` contain values, Java types, and SQL types, including for
nulls. **Bind values may contain secrets or personal data.** The example logs
only the SQL and does not print bind values. SQL itself can also contain
sensitive information; protect and configure logs accordingly.

For custom connection managers and codecs, pass the logger as the fourth
argument to `new Drizzql(connections, dialect, codecs, queryLogger)`.

## Transactions

Pass work through the explicit transaction handle:

```java
db.transaction(tx -> {
    var scopedTasks = tasks.using(tx);
    Task created = scopedTasks.insert(newTask).returning();
    scopedTasks.update()
            .set(Tasks.TITLE, "Created")
            .where(Tasks.ID.eq(created.id()))
            .execute();
    return created;
});
```

The callback has one owned connection. On success, Drizzql commits once. On any
failure, it rolls back and restores connection state before releasing the
connection. The handle is invalid after the callback ends.

`tasks.using(tx)` creates a scoped repository view. It must stay inside the
callback and shares the callback's connection, commit, rollback, codecs,
statement cache, and query logging.

## Nested transactions

`Transaction.transaction(...)` creates a JDBC savepoint:

```java
db.transaction(outer -> {
    tasks.using(outer).insert(first).execute();

    try {
        outer.transaction(inner -> {
            tasks.using(inner).insert(second).execute();
            throw new IllegalStateException("retry this part");
        });
    } catch (IllegalStateException expected) {
        // The savepoint is rolled back; the outer transaction can continue.
    }

    return null;
});
```

If an unsupported savepoint is detected, the nested body is not run. If a
nested failure escapes the outer callback, the outer transaction rolls back.

## Custom acquisition

Applications that integrate with a connection manager can implement
`ConnectionManager` and pass it to `Drizzql`. Implementations must return a
connection and release that same acquisition boundary exactly once.

## Spring Boot

Add `drizzql-spring-boot-starter`. For one eligible `DataSource`, the starter:

- creates a Spring-managed `Drizzql` bean;
- discovers the dialect from JDBC metadata when none is configured;
- acquires and releases connections through `DataSourceUtils`;
- participates in `PlatformTransactionManager` transactions.

Override dialect or DataSource selection:

```yaml
drizzql:
  dialect: postgresql
  data-source: primaryDataSource
```

Supported explicit dialect values are PostgreSQL, MySQL 8.4, and SQLite.
Provide your own `Drizzql` bean to back off from auto-configuration.
To enable query logging on the auto-configured bean, provide one `QueryLogger`
bean (or mark one `@Primary` when multiple are present):

```java
@Bean
QueryLogger queryLogger() {
    return QueryLogger.onCompletion(metrics ->
            log.info("SQL: {} [duration={} ms, success={}]",
                    metrics.sql(), metrics.elapsedNanos() / 1_000_000.0, metrics.success()));
}
```

The callback is also used for Spring-managed and nested transactions.

Calls made inside `@Transactional` reuse Spring's enclosing transaction:

```java
@Transactional
public Task createTask(CreateTask command) {
    Task created = tasks.insert(command.toTask()).returning();
    audit.insert(Audit.forTask(created)).execute();
    return created;
}
```

The repository, `JdbcTemplate`, and other Spring-managed JDBC calls share the
same transaction. Do not call `db.transaction(...)` around every repository
method unless explicit Drizzql nesting/savepoint behavior is required.

Do not expect a multi-statement relation graph to be a stable snapshot unless
the caller supplies a transaction with the required isolation level.

Next: [relations](relations.md) or [query data](query-data.md).
