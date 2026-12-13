---
layout: docs
title: Drift check
description: Use SchemaKit's read-only structural drift check for managed columns, keys, indexes, and unsupported objects.
permalink: /migrations/drift-check/
status: supported
toc: true
---

`SchemaKit.check()` compares the managed schema with a live JDBC database and
returns a read-only list of differences:

```java
List<SchemaDrift> drift = new SchemaKit(
        liveDataSource,
        expectedSchema,
        Dialects.POSTGRESQL).check();

if (!drift.isEmpty()) {
    drift.forEach(item -> System.err.printf(
            "DRIFT [%s] %s: %s%n",
            item.kind(), item.object(), item.message()));
}
```

## Structural checks

SchemaKit reads these JDBC metadata categories:

- managed table existence;
- columns, normalized JDBC type, and nullability;
- primary-key columns and order;
- expected foreign-key source, target table, and ordered columns;
- expected indexes, their columns, and uniqueness; and
- live indexes not accounted for by expected indexes or primary-key backing.

It normalizes `VARCHAR`/`TEXT` as equivalent and accounts for tested dialect
representations such as:

- SQLite `BIGINT` as `INTEGER`;
- SQLite UUID storage as text;
- SQLite timestamp storage as integer; and
- non-PostgreSQL UUID storage as text.

## Drift kinds

```java
public enum Kind {
    STRUCTURAL,
    UNSUPPORTED_OBJECT
}
```

Structural drift includes missing/extra columns, type/nullability differences,
key differences, missing foreign keys, and missing indexes.

On SQLite, live triggers and views attached to a managed table are reported as
unsupported objects. They are not automatically reconciled.

## What check does not compare

The current checker:

- does not validate migration history or Flyway checksums;
- does not compare column defaults, despite reading default metadata;
- does not compare generated identity expressions;
- does not validate check constraints, sequences, grants, routines, or most
  dialect-specific objects;
- does not report a live foreign key that is not listed in the expected schema;
  and
- does not mutate or repair the schema.

A clean check means the implemented metadata subset matches. It is not a
general database audit or proof that every migration was applied from a
particular version.

## Deployment check

Run structural drift checking after Flyway or another runner has completed.
Treat both `STRUCTURAL` and `UNSUPPORTED_OBJECT` results according to the
environment's migration policy. The CLI exits by throwing
`IllegalStateException` when drift is non-empty.

