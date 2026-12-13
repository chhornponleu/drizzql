---
layout: docs
title: Connection management and pooling
description: Connection acquisition, release, pooling responsibility, and per-operation transaction boundaries in Drizzql.
permalink: /database-and-execution/connection-management-and-pooling/
status: supported
toc: true
---

Drizzql is pool-neutral. It accepts a `DataSource` or `ConnectionManager` and
does not ship or configure a pool.

## Standalone ownership

`DataSourceConnectionManager` has a deliberately small contract:

```java
public Connection acquire() throws SQLException {
    return dataSource.getConnection();
}

public void release(Connection connection) throws SQLException {
    connection.close();
}
```

For every standalone operation, Drizzql:

1. calls `acquire()`;
2. prepares and executes JDBC work;
3. closes statements and result sets;
4. calls `release(connection)`, including after mapping and SQL failures.

If release itself fails after a successful operation, Drizzql reports a
`DataAccessException`. If another operation error is already in flight, the
release error is suppressed on that original error.

## Pool configuration belongs outside Drizzql

Use a production `DataSource` when pooling is required. HikariCP is commonly
supplied by `spring-boot-starter-jdbc`, as it is in the Spring demo, but Drizzql
core has no Hikari dependency and exposes no pool API.

Configure the pool for the workload:

- maximum and minimum connection counts;
- acquisition and validation timeouts;
- lifetime and idle policies;
- driver-specific connection initialization; and
- database-level limits and concurrency.

Connection initialization is important for settings that are connection-local.
For example, the SQLite demo enables foreign-key enforcement on each connection
through the driver `DataSource` and, in Spring, its Hikari connection-init
setting.

## Transactions reuse one acquisition

`db.transaction(...)` acquires one connection and keeps it for the callback.
Repository calls must be scoped with `.using(tx)`:

```java
db.transaction(tx -> {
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

The transaction owns commit or rollback on that connection and restores
`autoCommit` when Drizzql changed it. A `Transaction` handle is invalid after the
callback ends. The unscoped repository would acquire another connection, so do
not mix the two forms inside a callback.

Within the transaction, Drizzql may retain up to 16 normal and 16
generated-key `PreparedStatement` objects in per-transaction LRU caches. It
closes those statements before releasing the connection.

## Spring-owned connections

The starter participates in the current Spring transaction through
`DataSourceUtils`. Calls made by an auto-configured Drizzql repository,
`JdbcTemplate`, and other Spring JDBC clients can therefore share the
Spring-bound connection when they use the same `DataSource`.

The starter requires both a `DataSource` and a
`PlatformTransactionManager`. With multiple data sources, set
`drizzql.data-source` to the bean name; Drizzql does not guess which pool to
use.

## Do not keep borrowed resources

Never return a JDBC `Connection`, `PreparedStatement`, `ResultSet`, or transaction
handle from a callback and use it after Drizzql releases it. For lazy work, map
all required rows inside the operation and return ordinary Java values.
