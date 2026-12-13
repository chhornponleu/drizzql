---
layout: docs
title: Spring configuration
description: Configure Drizzql Spring Boot auto-configuration, exact dialect keys, DataSource selection, logging, and transactions.
permalink: /reference/spring-configuration/
status: supported
toc: true
---

## Support boundary

- **Supported:** Spring Boot auto-configuration for a selected `DataSource` and `PlatformTransactionManager`.
- **Limited:** dialect discovery recognizes the three built-in database profiles; multiple `DataSource` beans require an explicit bean name.
- **Unsupported:** automatic migrations, automatic custom codec discovery, or selecting a Drizzql dialect from arbitrary SQL database names.

## Dependency

```xml
<dependency>
  <groupId>io.github.chhornponleu</groupId>
  <artifactId>drizzql-spring-boot-starter</artifactId>
  <version>0.1.1</version>
</dependency>
```

The current parent build pins Spring Boot `3.4.4`.

## Exact keys

The starter binds these properties under the prefix `drizzql`:

| Key | Type | Meaning |
|---|---|---|
| `drizzql.dialect` | String | Optional explicit built-in dialect profile |
| `drizzql.data-source` | String | Optional Spring bean name for the `DataSource` |

```yaml
drizzql:
  dialect: postgresql
  data-source: primaryDataSource
```

Use the exact hyphenated keys shown above. A `dataSource` property nested under
another prefix is not a Drizzql setting.

## Auto-configuration conditions

`DrizzqlAutoConfiguration` runs after Spring's JDBC `DataSource` and transaction
manager auto-configurations. It requires:

- `Drizzql` and `DataSource` on the classpath;
- at least one `DataSource` bean;
- at least one `PlatformTransactionManager` bean;
- no existing `Drizzql` bean.

A user-provided `Drizzql` bean backs off from the starter.

## DataSource selection

When `drizzql.data-source` is blank or absent, the starter requires exactly
one `DataSource` bean. With multiple beans, it fails with a clear error and
asks for the bean-name key.

When configured, the selected bean must have the `DataSource` type:

```yaml
drizzql:
  data-source: reportingDataSource
```

The starter does not independently choose a transaction manager by bean name;
applications with multiple database transaction managers must provide a
coherent `PlatformTransactionManager` and DataSource wiring. This property
selects one source at startup, not a dynamic route. For explicit per-repository
binding or Spring routing data sources, see
[Multiple data sources](../integrations/spring-boot.md#multiple-data-sources).

## Dialect selection

Explicit values are trimmed and matched case-insensitively:

| Profile | Accepted values |
|---|---|
| PostgreSQL | `postgresql`, `postgres`, `pg` |
| MySQL 8.4 | `mysql`, `mysql8`, `mysql_84`, `mysql-8.4` |
| SQLite | `sqlite` |

When no explicit dialect is configured, `DialectDiscovery` reads
`DatabaseMetaData`. Product names containing PostgreSQL, MySQL/MariaDB, or
SQLite map to the corresponding built-in profile. MariaDB's name maps to the
MySQL 8.4 profile for discovery, but MariaDB is not a tested compatibility
target in this project.

## Connection and transaction behavior

The auto-configured bean is `SpringManagedDrizzql`. Its
`SpringConnectionManager` acquires and releases through Spring's
`DataSourceUtils`, so plain repository operations can participate in an
enclosing `@Transactional` boundary.

```java
@Transactional
public Task create(Task incoming) {
    Task saved = tasks.insert(incoming).returning();
    audit.insert(Audit.from(saved)).execute();
    return saved;
}
```

`db.transaction(...)` is implemented through `TransactionTemplate`. When called
inside an existing Spring transaction, it participates in that manager's
boundary. Inside `Transaction.transaction(...)`, nested Drizzql work uses a
JDBC savepoint.

## Query logger bean

Provide one available `QueryLogger` bean:

```java
@Bean
QueryLogger drizzqlLogger() {
    return QueryLogger.onCompletion(metrics ->
            meter.record(metrics.sql(), metrics.elapsedNanos(), metrics.success()));
}
```

If several logger beans exist, mark the selected bean `@Primary`. Bind values
can contain secrets and personal data; do not record them broadly.

## Custom registry or custom transaction integration

Spring auto-configuration constructs `CodecRegistry.defaults()`. It does not
discover a `CodecRegistry` bean. To change codecs, connection acquisition, or
transaction integration, define your own `Drizzql` bean and use the core
extension constructors. The starter backs off.

Flyway may be configured separately by the application. The starter neither
generates nor applies migrations.

See [dialect capabilities](dialect-capabilities.md) and
[custom connection manager](../advanced/custom-connection-manager.md).
