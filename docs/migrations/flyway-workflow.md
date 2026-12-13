---
layout: docs
title: Flyway workflow
description: Use SchemaKit generation for review and Flyway for versioned, repeatable application of Drizzql schema changes.
permalink: /migrations/flyway-workflow/
status: supported
toc: true
---

SchemaKit produces a candidate plan. Flyway applies reviewed files and records
the versions/checksums. Keep that separation in automation and production.

The demos place committed files under:

```text
src/main/resources/db/migration/sqlite/
src/main/resources/db/migration/postgresql/
```

## Generate from committed history

Start with a disposable database and rebuild it from the last reviewed
migration:

```java
Flyway.configure()
        .dataSource(previousDataSource)
        .locations("classpath:db/migration/postgresql")
        .load()
        .migrate();
```

Then define the expected Java schema and generate:

```java
MigrationPlan plan = new SchemaKit(
        previousDataSource,
        applicationSchema,
        Dialects.POSTGRESQL).generate();

if (!plan.reviewItems().isEmpty()) {
    // Resolve the plan before accepting SQL.
}
```

## Review and commit a versioned file

Inspect generated statements for:

- identity/autoincrement semantics not expressed by the generator;
- column defaults;
- data backfills;
- constraints/indexes not managed by the kit;
- lock duration and deployment compatibility; and
- all review items.

Commit the reviewed result as an explicit version such as:

```text
V5__add_project_lookup.sql
```

Do not let an application regenerate or apply arbitrary SQL during startup.
Flyway remains the source of committed migration order.

## Test with representative data

Before deployment:

1. migrate a test database to the preceding version;
2. seed or restore representative rows;
3. apply the proposed Flyway version;
4. assert data survival and invariants;
5. run SchemaKit generation and require an empty plan; and
6. run `SchemaKit.check()` and require no drift.

The demo's Todo migration test follows this pattern: migrate to version 3,
insert existing data, migrate to the latest version, and verify that the older
row and nested read still work.

## PostgreSQL and SQLite

Use the corresponding Flyway location and JDBC driver. SQLite migration tests
use file-backed databases, and the application configures foreign-key
enforcement. Test any table rebuild against actual foreign keys, triggers, and
indexes.

## MySQL recovery

MySQL DDL can commit implicitly. If an interrupted migration leaves some
objects changed:

1. inspect the live schema, not only Flyway history;
2. compare it with the reviewed intended state;
3. write a reviewed repair or baseline migration;
4. keep Flyway's history consistent with the actual database; and
5. re-run generation and drift checks from a rebuilt baseline.

Do not assume re-running the original versioned file is atomic or safe.

