---
layout: docs
title: SQL logging and metrics
description: Capture rendered SQL, typed bind values, elapsed JDBC-operation time, and success outcomes with QueryLogger.
permalink: /database-and-execution/sql-logging-and-metrics/
status: supported
toc: true
---

`QueryLogger` is opt-in. Drizzql calls it synchronously for rendered operations
on the calling thread.

## Log rendered SQL

The interface's functional method runs before JDBC preparation:

```java
QueryLogger logger = (sql, binds) ->
        log.info("SQL: {}", sql);

Drizzql db = new Drizzql(dataSource, Dialects.POSTGRESQL, logger);
```

`binds` are ordered `Bind<?>` values and retain the Java type, `SqlType`, and
source expression, including typed nulls. SQL rendering does not inline
application values, so the example above logs placeholders only.

## Completion metrics

Use `QueryLogger.onCompletion(...)` for elapsed time and outcome:

```java
QueryLogger logger = QueryLogger.onCompletion(metrics ->
        log.info(
                "SQL: {} [duration={} ms, success={}]",
                metrics.sql(),
                metrics.elapsedNanos() / 1_000_000.0,
                metrics.success()));
```

`QueryMetrics` contains:

```java
record QueryMetrics(
        String sql,
        List<Bind<?>> binds,
        long elapsedNanos,
        boolean success) {}
```

Elapsed time uses `System.nanoTime()` and covers statement preparation,
binding, execution, result fetching, mapping, and statement/result-set closure.
It excludes:

- SQL rendering;
- connection acquisition and standalone release;
- transaction commit and rollback; and
- logger callback time.

Therefore `success=true` means that one JDBC action completed. It is not a
transaction commit signal.

## Implement both callbacks

A logger can receive attempts and outcomes:

```java
QueryLogger logger = new QueryLogger() {
    @Override
    public void log(String sql, List<Bind<?>> binds) {
        audit.attempt(sql);
    }

    @Override
    public void completed(QueryMetrics metrics) {
        audit.complete(metrics);
    }
};
```

The pre-query callback receives relation batches, nested-transaction calls, and
failed JDBC attempts. Completion also runs after mapping or SQL failures, with
`success=false`. A rendering error or an exception from the pre-query callback
produces no completion event.

For a JDBC batch, Drizzql emits one pre-query callback per rendered input and
one completion metric per input. All metrics in that batch carry the elapsed
time of the overall batch execution represented by the operation, not an
isolated per-row timer.

## Failure semantics

- If `log(...)` throws, preparation and execution do not happen.
- If `completed(...)` throws after a successful standalone operation, the
  exception propagates even though the write may already have run.
- Inside an owned transaction, the logger exception causes rollback if it
  escapes the callback.
- If an operation already failed, a completion logger exception is suppressed
  on that original failure.

For synchronous shared-database use, logger implementations and their sinks
must be thread-safe. Avoid blocking work in callbacks.

## Protect sensitive values

Bind values can contain passwords, tenant identifiers, tokens, JSON, and
personal data. SQL can also contain sensitive literals when generated outside
Drizzql. Prefer structured redaction and access-controlled log destinations.

Drizzql does not log calls issued directly through `Connection`, `JdbcTemplate`,
Flyway, or another data layer. The logger observes Drizzql query-object,
repository, and relation execution only.

## Spring injection

The starter resolves at most one `QueryLogger` bean:

```java
@Bean
QueryLogger drizzqlLogger() {
    return QueryLogger.onCompletion(
            metrics -> log.info("{} ms", metrics.elapsedNanos() / 1_000_000.0));
}
```

If multiple logger beans exist, select the intended bean as `@Primary`. That
logger is used by top-level and nested operations on the auto-configured
`Drizzql`.
