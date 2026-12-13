---
layout: docs
title: Generate
description: Generate read-only, reviewable migration statements with SchemaKit and understand its safe change scope.
permalink: /migrations/generate/
status: supported
toc: true
---

`SchemaKit.generate()` reads JDBC metadata and compares it with the
`SchemaDefinition`. It returns a plan; it does not execute the plan.

```java
SchemaKit kit = new SchemaKit(
        previousDataSource,
        schema,
        Dialects.POSTGRESQL);

MigrationPlan plan = kit.generate();
```

The `DataSource` should represent a disposable database reconstructed from the
previous committed migrations. Generating against a hand-edited or uncertain
live schema loses the reproducibility that the workflow is intended to
provide.

## Statements generated automatically

The initial generator emits only conservative additive operations:

- a `CREATE TABLE` for a managed table that is missing;
- required create-index statements for that new table;
- a nullable `ADD COLUMN`;
- and missing indexes on an existing table.

A new table includes declared columns, nullability, primary key, and registered
foreign keys. SQL type mapping includes:

- `TIMESTAMPTZ`/`DATETIME(6)`/`INTEGER` for `Instant`;
- PostgreSQL `UUID`, MySQL `CHAR(36)`, and SQLite `TEXT`;
- PostgreSQL `JSONB`; and
- dialect-appropriate binary and numeric types.

Creation does not emit generated identity or default expressions. Those are
represented by repository markers, but the generator's SQL does not derive an
`AUTO_INCREMENT`, `BIGSERIAL`, `AUTOINCREMENT`, or default clause.

## Review-sensitive changes

Generation creates review items instead of SQL for:

- adding a non-null column to an existing table;
- one likely rename (one missing expected column and one extra live column);
- type or nullability changes;
- primary-key changes;
- added/changed foreign keys;
- unmanaged live columns (possible drops); and
- unsupported objects.

SQLite type, nullability, key, and drop-equivalent changes are normally labeled
for a table rebuild rather than a direct `ALTER`.

## Inspect the plan

```java
for (ReviewItem item : plan.reviewItems()) {
    System.err.printf(
            "REVIEW [%s] %s: %s%n",
            item.kind(),
            item.object(),
            item.message());
}

String sql = plan.sql();
```

`plan.sql()` joins `statements()` with `";\n"` and a final semicolon. It is empty
when no statements were generated. `plan.isEmpty()` is true only when both
statements and review items are empty.

Do not discard review items and apply the remaining statements blindly. The CLI
uses a stricter policy: if any review item exists, it writes no SQL at all.

## Close the loop

After a reviewed migration is applied, rebuild the test database and run
generation again. Add a test or release check that requires `plan.isEmpty()`.
Then run [`check()`](drift-check.md) to compare the live structure separately.

