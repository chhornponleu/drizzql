---
layout: docs
title: Public API
description: A module and package summary of the Drizzql 0.1.0-SNAPSHOT public surface.
permalink: /reference/public-api/
status: supported
toc: true
---

## Support boundary

- **Supported:** the public classes and interfaces in the three published modules summarized below.
- **Limited:** this project is currently `0.1.0-SNAPSHOT`; package internals and package-private implementation helpers are not API documentation.
- **Unsupported:** inventing ORM-style repositories, query operators, migration application, or plugin systems not present in source.

This page summarizes modules and entry points. It is not generated Javadoc and
does not claim binary compatibility for snapshot artifacts.

## Modules

| Module / artifact | Primary responsibility |
|---|---|
| `dev.drizzql:drizzql-core:0.1.0-SNAPSHOT` | Schema declarations, query objects, repositories, JDBC execution, codecs, mapping, transactions, and relations |
| `dev.drizzql:drizzql-spring-boot-starter:0.1.0-SNAPSHOT` | Spring Boot `Drizzql` auto-configuration and transaction-aware connection use |
| `dev.drizzql:drizzql-kit:0.1.0-SNAPSHOT` | Schema generation, read-only drift checks, and `SchemaKitCli` |

```xml
<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-core</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Java 21 is required by the build.

## `dev.drizzql.schema`

The schema package describes physical database references:

- `Table`, `Column<T>`, `ComparableColumn<T>`, and `StringColumn`;
- `SqlType`;
- `Key`;
- `ForeignKey`.

`Table` declarations retain table identity, nullability, generated/default
metadata, ordered primary-key metadata, and aliases. `ForeignKey` and `Key`
retain complete ordered column references.

## `dev.drizzql.query`

The query package provides immutable statement objects:

- `Select`;
- `Insert` and `InsertRow`;
- `Update`;
- `Delete`;
- `Condition` and `Expression<T>`;
- `ConflictUpdate`;
- `Projection<T>`, `Join`, `Ordering`;
- `Assignment<T>`, `Literal<T>`, and `Excluded<T>`;
- `Bind<T>` and `RenderedQuery`.

Builders return a new state. Rendering returns parameterized SQL and ordered
typed binds. It also validates dialect-specific returned-row and conflict
behavior before execution.

No public aggregate, grouping, having, subquery, raw-fragment, or `DISTINCT`
builder is part of the documented API contract. `innerJoin`, `leftJoin`,
`rightJoin`, and `fullJoin` exist; the database still determines which emitted
join syntax is accepted.

## `dev.drizzql.repository`

The ordinary entity surface starts with a concrete subclass of:

```java
abstract class DrizzqlRepository<T>
```

It exposes `insert`, `insertAll`, `insertBatch`, `update`, `updateBatch`,
`delete`, `select`, `findByKey`, and `using(Transaction)`.

Supporting terminal types include:

- `RepositoryInsert<T>`;
- `RepositoryInsertAll<T>`;
- `RepositoryInsertBatch<T>`;
- `RepositoryUpdate<T>` and `RepositoryEntityUpdate<T>`;
- `RepositoryUpdateBatch<T>`;
- `RepositoryDelete<T>` and `RepositoryEntityDelete<T>`;
- `RepositorySelect<T>`;
- `RepositorySession<T>`;
- `RepositoryMapping<T>`;
- `RepositoryRelation<P, C>` and `RepositoryRelationQuery<T>`.

Drizzql repositories are classes, not Spring Data-style generated
interfaces.

## `dev.drizzql.jdbc`

Execution and transaction entry points include:

- `Drizzql`;
- `Transaction` and `TransactionBody<T>`;
- `ConnectionManager` and `DataSourceConnectionManager`;
- `CodecRegistry` and `JdbcCodec<T>`;
- `QueryLogger` and `QueryMetrics`;
- `RowMapper<T>`, `Row`, and `Records.mapper(...)`;
- `DataAccessException` and `MappingException`.

Top-level `Drizzql` operations own one connection boundary. `Transaction`
represents an active callback scope and nested savepoints.

## `dev.drizzql.relation`

Explicit graph loading is exposed through:

- `Relationship`;
- `QueryExecutor`;
- `RelationLoader`;
- `RelationQuery<R>` and `RelationEdge<P, C>`;
- `Relation<P, C>` and `RelationDescriptor<P, C>`;
- `RelationOptions`;
- `RowKey` and `RelatedRows<R, C>`;
- `RelationResult<R>`.

`QueryExecutor` also provides relation-query entry points when its root is a
record class. Record-derived projection and key extraction are internal
implementation details, not separately public classes.

The graph API assembles explicit immutable views of roots and loaded related
rows. It provides no tracking or lazy-loading state.

## `dev.drizzql.sql`

Dialect entry points are:

- `Dialect`;
- `Dialects.POSTGRESQL`, `Dialects.MYSQL_84`, and `Dialects.SQLITE`;
- `DialectCapabilities`;
- `UnsupportedDialectFeatureException`.

The capability record describes quoting, pagination, returned rows, generated
keys, conflict syntax, and bind limits.

## Spring module

`drizzql-spring-boot-starter` publishes:

- `DrizzqlAutoConfiguration`;
- `DrizzqlProperties`;
- `DialectDiscovery`;
- `SpringConnectionManager`;
- `SpringManagedDrizzql`.

Applications normally inject a `Drizzql` bean. The package's public classes
also support explicit construction when the application owns its Spring
configuration.

## Schema Kit module

`drizzql-kit` publishes:

- `SchemaDefinition`;
- `SchemaProvider`;
- `SchemaKit`;
- `SchemaChecker`;
- `MigrationGenerator`;
- `MigrationPlan`;
- `SchemaDrift`;
- `ReviewItem`;
- `JdbcSchemaReader` and its public snapshot records through
  `DatabaseSchema`;
- `SchemaKitCli`.

Generation returns SQL and review items. It does not apply migrations or own
schema migration history.

See [repository terminals](repository-terminals.md) for operation results and
[errors](errors.md) for public failure categories.
