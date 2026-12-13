---
layout: docs
title: Requirements and compatibility
description: Review Java, build, JDBC, database, driver, and dialect requirements for the current Drizzql source.
permalink: /getting-started/requirements-and-compatibility/
status: supported
toc: true
---

The current build enforces Java 21 and Maven 3.9.0 or newer. Applications also
need a JDBC driver and a `DataSource`; Drizzql does not bundle a connection
pool or create database schema.

## Baseline

| Requirement | Current source baseline |
|---|---|
| Java | 21, specifically the Maven enforcer range `[21,22)` |
| Maven | 3.9.0 or newer |
| JDBC | A `javax.sql.DataSource` and database-specific driver |
| Spring integration | Spring Boot 3.4.4 |
| Schema management | External migrations; `drizzql-kit` is optional |

The parent build excludes compatibility-tagged tests by default. The normal
suite covers core, renderer, repository, transaction, relation, and SQLite
behavior.

## Pinned databases and drivers

| Engine | Tested engine | Tested driver |
|---|---|---|
| PostgreSQL | 17.12 | `org.postgresql:postgresql:42.7.5` |
| MySQL | 8.4.13 | `com.mysql:mysql-connector-j:9.2.0` |
| SQLite | Embedded driver engine | `org.xerial:sqlite-jdbc:3.49.1.0` |

Only combinations that pass the compatibility suite are considered valid
release combinations. Another server or driver version may work, but this
source does not promise compatibility merely because its dialect name matches.

The gated validation command is:

```shell
./mvnw -Pcompatibility \
  -pl drizzql-tests,drizzql-demo-spring \
  -am verify
```

It requires a Docker-compatible Testcontainers runtime.

## Dialect capabilities

| Feature | PostgreSQL | MySQL 8.4 | SQLite |
|---|---:|---:|---:|
| Entity CRUD | Supported | Supported | Supported |
| Column joins and projections | Supported | Supported for supported join forms | Supported for supported join forms |
| `INSERT`, `UPDATE`, and `DELETE` returning | Supported | Unsupported | Supported |
| Single generated key | Supported | Supported | Supported |
| Conflict update | `ON CONFLICT` | `ON DUPLICATE KEY UPDATE` | `ON CONFLICT` |
| `UUID` storage | Native | Character string | Text |
| `JSONB` codec | Supported | Unsupported | Unsupported |

MySQL returning requests fail during rendering, before JDBC performs the
write. Use `.generatedKey()` for a single inserted row. PostgreSQL and SQLite
can use `.returning()` to retrieve a mapped entity.

Conflict updates are dialect-specific. Select `onConflict...` APIs for
PostgreSQL and SQLite and `onDuplicateKeyUpdate(...)` for MySQL.

## Limits to plan for

- Generated-key retrieval is a single-row insert operation.
- A generated-key request cannot be combined with a conflict insert or
  returned rows.
- Batch methods do not return rows or generated keys.
- Direct query objects do not automatically split a large bind list. Relation
  batching does respect its configured budget and the dialect's bind limit.
- `UPDATE` and `DELETE` require an explicit `WHERE` condition.
- The builder exposes right and full joins, but actual engine support is still
  database-specific. SQLite and MySQL do not provide a portable full-join
  guarantee.
- `JSONB` is currently encoded only for PostgreSQL.

The renderer fails early for capabilities it knows are unsupported. Database
permissions, SQL support outside the declared capability model, lock behavior,
and isolation remain engine concerns.

Next: [Database connection](database-connection.md).

