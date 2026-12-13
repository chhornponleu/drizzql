---
layout: docs
title: Database connection
description: Construct a Drizzql executor from a DataSource and connect it to a concrete SQL dialect.
permalink: /getting-started/database-connection/
status: supported
toc: true
---

Drizzql receives connections through a `javax.sql.DataSource`. The application
owns the pool, credentials, URL, and shutdown lifecycle. Drizzql acquires a
connection for one operation, releases it afterward, and uses a single
connection for an explicit transaction.

## Core application

Choose a dialect at construction time:

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import org.sqlite.SQLiteDataSource;

SQLiteDataSource dataSource = new SQLiteDataSource();
dataSource.setUrl("jdbc:sqlite:drizzql-demo.sqlite");

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
```

For another server, use its driver's or pool's `DataSource` and select
`Dialects.POSTGRESQL` or `Dialects.MYSQL_84`. Keep the URL and credentials
outside source control.

Each call through `db` or a top-level repository borrows a connection. DDL and
migration execution remain separate.

## PostgreSQL and SQLite foreign keys

The Java schema documents expected columns and key order. It does not create
or enable database constraints. Run committed migrations before the
application queries, and ensure connection initialization is appropriate for
the engine.

For example, the Spring demo enables SQLite foreign-key enforcement on every
connection:

```yaml
spring:
  datasource:
    url: jdbc:sqlite:drizzql-demo-spring.sqlite
    hikari:
      connection-init-sql: PRAGMA foreign_keys = ON
```

## Spring Boot

Add the starter, a JDBC driver, and `spring-boot-starter-jdbc`. If there is one
`DataSource`, the starter selects it automatically:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/drizzql
    username: drizzql
    password: ${DRIZZQL_DATABASE_PASSWORD}

drizzql:
  dialect: postgresql
```

If the application defines more than one `DataSource`, name the one Drizzql
should use:

```yaml
drizzql:
  dialect: postgresql
  data-source: reportingDataSource
```

Without `drizzql.dialect`, the starter inspects JDBC metadata. Recognized
product names select PostgreSQL, MySQL/MariaDB, or SQLite. Explicit
configuration is preferable for a production build because compatibility is
tested only against the pinned combinations.

## Transactions

Core users can pass a `Transaction`-scoped repository to an explicit
transaction:

```java
ProjectGraph.Task created = db.transaction(tx ->
        tasks.using(tx)
                .insert(new ProjectGraph.Task(
                        "acme", 0, 42L, null, "Ship docs"))
                .returning());
```

All repository calls made through `using(tx)` share the transaction's
connection. Uncaught failures roll back, and a normal return commits.

In Spring, the starter's `SpringManagedDrizzql` participates in the current
Spring transaction. `@Transactional` can therefore cover repository methods
without calling `db.transaction(...)`.

## Diagnostics

A custom `QueryLogger` can observe SQL, bind values, and completion metrics.
The logger is synchronous. Bind values can contain secrets or personal data,
so production logging should omit or redact them:

```java
QueryLogger logger = (sql, binds) -> {
    System.out.println(sql);
    System.out.println("bind count = " + binds.size());
};

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE, logger);
```

Continue with the [quick start](quickstart.md), or read the
[architecture](../concepts/architecture.md) first.

