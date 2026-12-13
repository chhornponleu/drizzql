---
layout: docs
title: Review items
description: Interpret SchemaKit review-item kinds and resolve ambiguous, destructive, type, rebuild, and unsupported-object changes.
permalink: /migrations/review-items/
status: supported
toc: true
---

A `MigrationPlan` separates generated statements from `ReviewItem` records:

```java
record ReviewItem(
        Kind kind,
        String object,
        String message) {}
```

The kinds are:

| Kind | Meaning |
| --- | --- |
| `DESTRUCTIVE` | A change such as a non-null addition, primary/foreign key change, or possible drop needs an explicit plan |
| `AMBIGUOUS_RENAME` | There is exactly one missing expected column and one extra live column |
| `TYPE_CHANGE` | Column type or nullability differs outside SQLite's rebuild path |
| `TABLE_REBUILD` | SQLite requires an explicit and reviewed table rebuild strategy |
| `UNSUPPORTED_OBJECT` | The reader found an object outside managed generation, such as a SQLite trigger/view |

The plan may contain useful additive statements and review items at the same
time. That combination means generation is not ready to write: fix the reason
for review first or produce an explicit migration.

## Rename review

The detector does not guess whether an extra `old_note` column should become a
missing `note` column. It reports `AMBIGUOUS_RENAME` and stops other column-level
add/drop decisions for that table.

Resolve the intent with reviewed SQL, for example a dialect-supported rename
that preserves data. Then recreate the previous-state database, regenerate, and
confirm the plan is empty.

## Destructive and type changes

The generator does not automatically:

- drop a column;
- add a non-null column to populated data;
- change type or nullability;
- change a primary key; or
- add or change a foreign key.

Write the backfill, lock, conversion, index, constraint, and rollback strategy
for the affected database and dataset. A generated migration must not be
treated as an inferred data transformation.

## SQLite table rebuilds

For a SQLite type/nullability/key/drop-equivalent change, the plan emits
`TABLE_REBUILD`. A reviewed migration must define:

1. replacement table DDL;
2. data copy and conversion;
3. dependent index, trigger, and foreign-key handling;
4. foreign-key-check behavior;
5. table swap; and
6. post-migration validation.

SchemaKit intentionally does not synthesize that procedure.

## Unsupported objects

The current metadata reader emits unsupported objects for SQLite triggers and
views attached to a managed table. Extra indexes on a managed table are also
classified as unsupported drift during checking.

Keep required objects in reviewed, versioned migrations. If an object is
temporary or accidental, remove it explicitly and re-run both generation and
drift checking.

## CLI policy

On `generate`, `SchemaKitCli` prints every review item to standard error and
refuses to write the output file or any SQL to standard output when one exists.
This is deliberate: a partial plan should not be mistaken for a complete
migration.

