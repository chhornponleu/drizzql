---
layout: docs
title: Existing Java project
description: Add Drizzql incrementally to an existing Java 21 or Spring Boot application without replacing its DataSource or migration workflow.
permalink: /guides/existing-java-project/
status: supported
toc: true
---

Adopt Drizzql one repository at a time. It can coexist with direct JDBC and
`JdbcTemplate` when the application keeps a clear connection and transaction
ownership model.

## 1. Confirm the baseline

- Java 21 (and Maven 3.9.0 or newer when using this repository's Maven build);
- a JDBC `DataSource` for PostgreSQL, MySQL 8.4, or SQLite;
- an applied, versioned physical schema; and
- a Spring `PlatformTransactionManager` if using the starter.

## 2. Add the smallest artifact

Use `drizzql-core` for plain Java or existing manual wiring. Use
`drizzql-spring-boot-starter` for a Spring Boot application that already has a
`DataSource` and transaction manager. Add `drizzql-kit` only when the build
needs generation or drift checking.

See [Maven](../integrations/maven.md) or [Gradle](../integrations/gradle.md)
for exact coordinates and pinned drivers.

## 3. Describe one existing table

Create a `Table` whose names and key/nullability/type declarations match the
live schema:

```java
id = generatedBigintColumn("id");
title = varcharColumn("title", false);
key = primaryKey(id);
```

The table declaration does not migrate or introspect the live database.
Run [SchemaKit check](../migrations/drift-check.md), integration tests, or
ordinary migration review to confirm that the mapping agrees with DDL.

## 4. Model the entity

Start with a record whose component types and labels match the table:

```java
record Task(long id, String title) {}
```

For an existing JavaBean, provide a no-argument constructor, readable getters,
and setters for mapped properties. Use `RepositoryMapping.column(...)` for
non-conventional property names and `.ignore(...)` for properties not stored by
the table.

Generated/default metadata controls insert behavior. Make sure the physical
migration actually defines the corresponding identity/default behavior.

## 5. Wire one repository

```java
final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}
```

In Spring, declare the repository as a component and constructor-inject
`Drizzql`. In plain Java, share the same `Drizzql` and `DataSource` instance
among repositories.

Do not replace a working pool. Pass its `DataSource` to Drizzql, or select its
bean with `drizzql.data-source`.

## 6. Preserve existing transactions

Under Spring, keep Drizzql and `JdbcTemplate` on the same `DataSource` and
`PlatformTransactionManager`. A service can move one operation to a typed
repository while old code remains on `JdbcTemplate`.

In plain Java, use `db.transaction(...)` and `.using(tx)` only around work that
Drizzql owns. Code that commits or closes a connection outside Drizzql must use
the same explicit external boundary rather than a mix of ownership models.

## 7. Test the boundary

Start with:

- generated-key or returned-row behavior for the selected dialect;
- `UUID`, `Instant`, enum, and JSON values used by the table;
- rollback after one Drizzql and one legacy JDBC write;
- mapping nulls to wrapper types, not primitives;
- relation statement counts if replacing N+1 reads; and
- Flyway migration plus SchemaKit no-drift checks.

Then replace additional repositories. A single feature can retain direct JDBC
for query shapes not represented by the public builder; Drizzql is not required
to own every SQL statement.

