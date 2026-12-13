---
layout: docs
title: JDBC and DataSource
description: Construct Drizzql with JDBC DataSources, understand execution boundaries, and select an ownership model.
permalink: /database-and-execution/jdbc-and-datasource/
status: supported
toc: true
---

Drizzql executes typed query objects through JDBC. It does not open URLs or
create a connection pool itself.

## Construct from a `DataSource`

```java
DataSource dataSource = configuredDataSource();
Drizzql db = new Drizzql(dataSource, Dialects.POSTGRESQL);
```

This constructor wraps the `DataSource` with
`DataSourceConnectionManager`. A standalone operation obtains one connection,
executes the statement, maps or counts the result, closes JDBC resources, and
releases the connection.

For a SQLite demo, the source uses a `SQLiteDataSource` configured with a
file-backed JDBC URL:

```java
SQLiteDataSource dataSource = new SQLiteDataSource();
dataSource.setUrl("jdbc:sqlite:drizzql-demo.sqlite");
dataSource.setEnforceForeignKeys(true);
Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
```

## Data source ownership

Drizzql borrows and closes `Connection` instances but does not close the
`DataSource`, stop a pool, or own application startup/shutdown. The application
or container remains responsible for:

- driver registration and database credentials;
- pool creation, sizing, validation, and shutdown;
- connection-level settings and test-on-borrow policy;
- database migrations; and
- thread-safety of custom callbacks.

If the `DataSource` returns a pooled connection, closing it returns the
connection to the pool rather than physically closing the network session.

## One connection per operation

These examples each acquire and release a standalone connection:

```java
List<Task> rows = tasks.select().list();
int changed = tasks.update()
        .set(Tasks.TITLE, "Updated")
        .where(Tasks.ID.eq(1L))
        .execute();
```

Multiple calls are not implicitly atomic. Use
[`transaction(...)`](transactions-and-savepoints.md), Spring's transaction
management, or an external transaction boundary when several operations must
share state.

Relation loading can run one root query and one or more batched relationship
queries. It uses the supplied connection strategy, so those statements are not
a stable snapshot unless the enclosing application supplies a transaction.

## Custom connection ownership

Provide a `ConnectionManager` when the acquisition and release boundary belongs
to another integration:

```java
ConnectionManager connections = new ConnectionManager() {
    @Override
    public Connection acquire() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void release(Connection connection) throws SQLException {
        connection.close();
    }
};

Drizzql db = new Drizzql(connections, Dialects.POSTGRESQL);
```

An implementation must return an acquisition and release the same logical
acquisition exactly once. Do not return a wrapper whose `release` closes a
connection that the caller still owns.

The Spring starter uses `SpringConnectionManager`, which calls
`DataSourceUtils.doGetConnection(...)` and `releaseConnection(...)` so a
Spring-bound transaction can reuse the thread's connection.

## Direct JDBC remains direct

Code that uses `JdbcTemplate`, a `Connection`, Flyway, or another JDBC tool is
not automatically reported by Drizzql's query logger and does not pass through
Drizzql codecs. It can still share a Spring transaction when the tools use the
same transaction-aware `DataSource`.
