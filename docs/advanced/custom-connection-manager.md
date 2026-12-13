---
layout: docs
title: Custom connection manager
description: Integrate Drizzql with a custom JDBC acquisition and release boundary.
permalink: /advanced/custom-connection-manager/
status: supported
toc: true
---

## Support boundary

- **Supported:** custom `ConnectionManager` implementations for standalone execution and transactions.
- **Limited:** the manager owns acquisition and release only; it does not define SQL dialect or transaction semantics.
- **Unsupported:** a hidden transaction per repository call, connection takeover by Drizzql, or framework transaction integration through the core module alone.

## The contract

```java
public interface ConnectionManager {
    Connection acquire() throws SQLException;

    void release(Connection connection) throws SQLException;
}
```

`acquire()` returns the connection for one Drizzql operation or explicit
transaction. `release(connection)` must end that same acquisition boundary.
For a pool, release usually closes or returns a wrapper to the pool. Do not
release a different connection object.

A small delegating implementation can initialize each acquisition:

```java
final class PooledConnections implements ConnectionManager {
    private final DataSource dataSource;

    PooledConnections(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Connection acquire() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void release(Connection connection) throws SQLException {
        connection.close();
    }
}
```

Register it directly:

```java
Drizzql db = new Drizzql(
        new PooledConnections(dataSource),
        Dialects.POSTGRESQL);
```

For a plain `DataSource`, the built-in
`DataSourceConnectionManager` implements the same pair of calls. The Spring
starter uses `SpringConnectionManager`, which delegates to
`DataSourceUtils.doGetConnection(...)` and
`DataSourceUtils.releaseConnection(...)`.

## Operation boundaries

A top-level `select`, insert, update, delete, or batch:

1. acquires one connection;
2. prepares and closes statements and result sets;
3. maps the rows;
4. releases the acquired connection exactly once.

`db.transaction(...)` uses one acquired connection for the callback. Drizzql
sets auto-commit off when needed, commits once on success, rolls back on
failure, restores the previous auto-commit state when it changed it, closes
transaction statement caches, and then releases the connection.

A nested `Transaction.transaction(...)` uses a JDBC savepoint on that same
connection. It does not call `ConnectionManager` again.

## State and isolation

The manager can configure a connection at acquisition, but it must still honor
the JDBC contract:

- Return a usable connection or throw `SQLException`.
- Keep pool/session state suitable for the caller.
- Ensure release runs on success, mapping failure, SQL failure, and callback
  failure.
- Avoid exposing a connection handle that another caller can close while the
  transaction is active.
- Keep acquisition and release thread-safe when the `Drizzql` instance is
  shared.

If release fails after a successful operation, Drizzql throws
`DataAccessException`. If another failure is already active, the release error
is attached as a suppressed exception.

## Custom codecs and logging

Use the full constructor when the manager is paired with other extensions:

```java
Drizzql db = new Drizzql(
        connections,
        Dialects.SQLITE,
        CodecRegistry.defaults().withCodec(customCodec),
        queryLogger);
```

The registry and logger are shared by top-level operations, transaction
scopes, and nested savepoints.

Do not use a custom manager as a substitute for selecting the correct
`Dialect`, or for starting Spring-managed transactions. In Spring, either use
the starter or provide a `Drizzql` subclass/bean that acquires through the
same transaction-aware resource manager.

See [query logger](query-logger.md) for callback timing and
[performance](performance.md) for transaction statement reuse.
