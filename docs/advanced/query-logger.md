---
layout: docs
title: Query logger
description: Observe rendered SQL, ordered binds, JDBC timing, and operation outcomes with QueryLogger callbacks.
permalink: /advanced/query-logger/
status: supported
toc: true
---

## Support boundary

- **Supported:** synchronous pre-execution and completion callbacks for Drizzql-rendered operations.
- **Limited:** timings cover JDBC execution and mapping, not rendering, acquisition, or the outer transaction commit.
- **Unsupported:** logging SQL executed directly through JDBC, Flyway, `JdbcTemplate`, or another library.

## Configure logging

Logging is disabled by default. The functional form is a pre-execution callback:

```java
QueryLogger logger = (sql, binds) ->
        log.info("Executing SQL: {}", sql);

Drizzql db = new Drizzql(
        dataSource,
        Dialects.POSTGRESQL,
        logger);
```

The callback receives the rendered SQL and an ordered immutable list of
`Bind<?>` values. Each bind includes:

- `value()`;
- `javaType()`;
- `sqlType()`;
- the originating expression.

Values can contain credentials, tokens, tenant IDs, personal data, or complete
payloads. The example intentionally omits binds from the log message. SQL
itself can also be sensitive.

## Completion metrics

Use `QueryLogger.onCompletion(...)` when the logger needs timing and outcome:

```java
QueryLogger logger = QueryLogger.onCompletion(metrics ->
        log.info(
                "SQL: {} durationNs={} success={}",
                metrics.sql(),
                metrics.elapsedNanos(),
                metrics.success()));
```

`QueryMetrics` contains the SQL, copied bind list, monotonic elapsed
nanoseconds, and `success`. The elapsed interval includes:

- JDBC statement preparation;
- parameter binding;
- execution;
- result fetching;
- row mapping;
- statement and result-set closure.

It excludes:

- query rendering;
- connection acquisition and release;
- transaction commit or rollback;
- the logger callbacks themselves.

`success` means the JDBC operation and its mapping completed without an error.
It does not prove that an enclosing transaction committed.

## Receive both callbacks

Implement the default `completed(...)` method when both attempt data and final
metrics are useful:

```java
QueryLogger logger = new QueryLogger() {
    @Override
    public void log(String sql, List<Bind<?>> binds) {
        log.debug("attempt {}", sql);
    }

    @Override
    public void completed(QueryMetrics metrics) {
        log.debug(
                "complete durationNs={} success={}",
                metrics.elapsedNanos(),
                metrics.success());
    }
};
```

Callbacks run synchronously on the application thread. A logger shared by
multiple threads must be thread-safe.

## Batch operations

For a JDBC batch, `log(...)` is called once for each rendered query before
batch preparation and execution. `completed(...)` is also called once per
rendered query after the batch attempt. The metrics use the elapsed duration
of that batch attempt; they are not separate per-row JDBC timers.

Compatible consecutive statements can share one prepared `executeBatch()`.
They are considered compatible when SQL and each ordered bind's Java and SQL
type match. Input and count order are preserved.

## Failure behavior

Rendering happens before logging. Therefore, a render-time validation error
does not produce an attempt event.

If `log(...)` throws, the current statement is not prepared or executed. If
this happens inside `db.transaction(...)`, the callback failure rolls the
transaction back.

If `completed(...)` throws after a successful standalone operation, that
logger exception propagates even though the database write may already be
visible or committed. Applications must not assume a completion-logger failure
undoes a standalone write.

When an operation already failed, a completion-logger failure is attached as a
suppressed exception rather than replacing the original database or mapping
failure. The same policy is applied while closing transaction statements and
releasing connections.

## Spring Boot

With the starter, provide a single available `QueryLogger` bean, or mark one
as primary when several exist:

```java
@Bean
QueryLogger queryLogger() {
    return QueryLogger.onCompletion(metrics -> {
        // Export to your application metrics system without logging bind values.
    });
}
```

The logger is used for standalone, Spring-managed, and nested Drizzql
transactions. It does not observe SQL issued directly through other Spring
JDBC components.

See [errors](../reference/errors.md) for exception preservation and
[performance](performance.md) for interpreting the timing boundary.
