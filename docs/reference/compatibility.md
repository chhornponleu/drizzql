---
layout: docs
title: Compatibility
description: Supported Java, database, JDBC driver, framework, and test-gate versions for the current Drizzql snapshot.
permalink: /reference/compatibility/
status: limited
toc: true
---

## Support boundary

- **Supported:** the exact Java, engine, driver, and test combinations below when the corresponding validation gate passes.
- **Limited:** `0.1.0-SNAPSHOT` is not a released artifact, so this matrix is a source-build guarantee rather than a published binary contract.
- **Unsupported:** unlisted engines, unsupported Java versions, untested driver/engine combinations, and MariaDB-specific guarantees.

## Runtime and build baseline

| Component | Pinned or required version |
|---|---|
| Java | 21; Maven Enforcer accepts `[21,22)` |
| Maven | 3.9.0 or newer |
| Drizzql | `0.1.0-SNAPSHOT` |
| Maven Compiler Plugin | 3.13.0 |
| JUnit | 5.12.2 |
| Testcontainers | 1.21.4 |
| Spring Boot | 3.4.4 |

Maven's default build excludes tests tagged `compatibility`. The compatibility
profile removes that exclusion.

The Testcontainers BOM takes precedence over Spring Boot's managed version.
The pinned 1.21.4 release supports recent Docker Engine API changes. CI checks
Docker availability before Maven runs; a missing daemon remains a failed
compatibility gate rather than skipping the PostgreSQL and MySQL tests.

## Database matrix

| Engine | Pinned engine | JDBC driver | Default gate | Compatibility gate |
|---|---|---|---|---|
| SQLite | Engine embedded by Xerial | `org.xerial:sqlite-jdbc:3.49.1.0` | Core CRUD, mapping, codecs, transactions, repositories, relations, Kit, demos, and benchmark smoke | Every default build |
| PostgreSQL | `postgres:17.12` Testcontainer | `org.postgresql:postgresql:42.7.5` | Renderer and unit coverage that does not require a server | `-Pcompatibility` TCK and Spring demo checks |
| MySQL | `mysql:8.4.13` Testcontainer | `com.mysql:mysql-connector-j:9.2.0` | Renderer and unit coverage that does not require a server | `-Pcompatibility` shared engine TCK |

The default suite is centered on file-backed SQLite. The PostgreSQL/MySQL TCK
covers:

- CRUD query objects;
- generated/default-related record repository operations;
- codecs for enum, UUID, and `Instant`;
- transaction rollback;
- insert/update JDBC batches;
- multi-row insert and dialect conflict syntax;
- resource release after mapper/SQL failure;
- one batched relation SELECT across multiple roots.

The Spring compatibility command also builds and tests the Spring demo with
its pinned starter and migration resources.

## Validation commands

Fast/default gate:

```bash
./mvnw verify
./mvnw install -DskipTests
./mvnw -f quickstarts/core/pom.xml verify
```

Database compatibility gate:

```bash
./mvnw -Pcompatibility \
  -pl drizzql-tests,drizzql-demo-spring \
  -am \
  verify
```

The Testcontainer tests use the pinned images above. Local shared-TCK tests can
instead be enabled with `DRIZZQL_POSTGRES_URL` or `DRIZZQL_MYSQL_URL`.
Optional credentials use `DRIZZQL_POSTGRES_USER`,
`DRIZZQL_POSTGRES_PASSWORD`, `DRIZZQL_MYSQL_USER`, and
`DRIZZQL_MYSQL_PASSWORD`.

The PostgreSQL Spring demo has its own local override:
`DRIZZQL_SPRING_POSTGRES_URL`, `DRIZZQL_SPRING_POSTGRES_USER`, and
`DRIZZQL_SPRING_POSTGRES_PASSWORD`. A missing Spring-specific user or password
falls back to the shared PostgreSQL environment variables or the test default.

## What compatibility means

The matrix means a database/driver pair passed the shared source TCK, relation
checks, and applicable demo checks for the pinned combination. It does not:

- guarantee every server option or version;
- make MariaDB a MySQL substitute;
- cover an unpinned JDBC driver release;
- certify every SQL feature an engine supports outside the Drizzql builder;
- certify application migration SQL or data preservation;
- publish support for a snapshot artifact.

Use a lower or higher-level JDBC benchmark and the full project verification
before changing a pinned version.

See [dialect capabilities](dialect-capabilities.md) for behavior differences
between these supported profiles.
