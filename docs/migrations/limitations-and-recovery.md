---
layout: docs
title: Limitations and recovery
description: Current SchemaKit generation boundaries, read-model limitations, and recovery steps for partial or destructive migrations.
permalink: /migrations/limitations-and-recovery/
status: supported
toc: true
---

SchemaKit is intentionally conservative. A review item means the library has
not proven that an automated statement preserves schema intent and data.

## Generation limitations

The current generator does not synthesize:

- column renames;
- column drops;
- type or nullability conversion;
- primary-key or foreign-key alterations;
- data backfills or transformations;
- arbitrary table-rebuild procedures;
- generated/default/identity expressions;
- check constraints, triggers, views, grants, sequences, or routines;
- migration undo steps; or
- Flyway versions, locations, checksums, or history repair.

Creating a missing table includes its declared primary key and managed foreign
keys, but not every physical feature required by an application. Review the
result against the production DDL.

## Metadata limitations

The reader covers JDBC metadata for managed columns, keys, indexes, and
foreign keys. SQLite receives additional trigger/view inspection. Types are
normalized to Drizzql's finite `SqlType` model, so an unsupported metadata type
can fail with `IllegalArgumentException` rather than being treated as a
managed type.

The checker currently ignores defaults and identity expressions and does not
compare Flyway state. Extra tables are outside the managed scope and are not
reported as schema drift merely because they exist.

## Apply-time limitations

SchemaKit is not a transactional migration executor. `MigrationPlan.sql()` is
text for a human and a migration runner. Applying it directly with a JDBC
`Statement`, as the kit unit test does to verify a small additive plan, does
not provide production migration tracking or repair semantics.

MySQL can implicitly commit DDL. PostgreSQL and SQLite have their own table/DDL
constraints. Test the actual target engine.

## Recover a partial migration

1. Stop automated retries and preserve the database state and migration logs.
2. Inspect JDBC metadata and the physical database directly.
3. Compare actual objects with the reviewed migration and Flyway history.
4. Determine whether to repair, baseline, replace, or start from a rollback
   artifact. Do not guess from the Java schema alone.
5. Add an explicit, reviewed recovery migration.
6. Re-run the migration on a clone and validate data and application queries.
7. Rebuild a schema from committed migrations, require an empty generated diff,
   and run a drift check.

For destructive data changes, take a database backup or restorable snapshot and
document the tested rollback window. Drizzql's JDBC transaction cleanup does not
roll back DDL that the engine already committed.

