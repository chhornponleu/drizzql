---
layout: docs
title: Supported databases
description: Pinned JDBC drivers, tested database versions, and the support scope of the Drizzql compatibility suite.
permalink: /database-and-execution/supported-databases/
status: supported
toc: true
---

Drizzql targets three JDBC databases. The release baseline is tied to the
versions in the root `pom.xml`; an unpinned driver or a different major server
version is outside the tested matrix.

| Database | Drizzql dialect | Database version used by compatibility tests | JDBC driver |
| --- | --- | --- | --- |
| PostgreSQL | `Dialects.POSTGRESQL` | `postgres:17.12` | `org.postgresql:postgresql:42.7.5` |
| MySQL 8.4 | `Dialects.MYSQL_84` | `mysql:8.4.13` | `com.mysql:mysql-connector-j:9.2.0` |
| SQLite | `Dialects.SQLITE` | Embedded SQLite from the pinned driver | `org.xerial:sqlite-jdbc:3.49.1.0` |

The repository currently builds on Java 21 and uses Drizzql version
`0.1.0-SNAPSHOT`.

## What the test matrix covers

The shared PostgreSQL/MySQL compatibility TCK exercises:

- repository and query-object CRUD;
- generated keys and returned rows where supported;
- enum, `UUID`, and `Instant` codecs;
- rollback and resource release after mapper or SQL failures;
- insert/update/delete returning, multi-row inserts, and conflict updates;
- JDBC batches; and
- batched composite-key relationship loading.

PostgreSQL and MySQL run in Testcontainers with the exact image versions above.
Local-server variants are also available through environment variables.
SQLite is exercised by the core JDBC, repository, relation, Spring, kit, demo,
and benchmark tests with the pinned JDBC artifact.

## Support boundaries

A registered dialect controls identifier quoting, pagination, `RETURNING`,
generated-key handling, conflict syntax, and relation-loader bind budgets. It
does not add an ORM layer, a connection pool, or a schema DDL DSL.

Dialect discovery recognizes PostgreSQL, MySQL/MariaDB product names, and
SQLite. That convenience does **not** make MariaDB or arbitrary PostgreSQL,
MySQL, and SQLite versions part of the supported compatibility matrix.

Review the engine-specific caveats before relying on a feature:

- [PostgreSQL](postgresql.md)
- [MySQL 8.4](mysql-8-4.md)
- [SQLite](sqlite.md)

## Repeat the compatibility check

```bash
./mvnw test
./mvnw -Pcompatibility -pl drizzql-tests,drizzql-demo-spring -am verify
```

The first command runs the normal Java 21 suite. The second enables the
`compatibility` tests and requires a Docker-compatible Testcontainers runtime,
unless the local-database variants are enabled through their documented
environment variables.
