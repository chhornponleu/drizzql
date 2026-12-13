---
layout: docs
title: PostgreSQL
description: PostgreSQL SQL behavior, pinned versions, codecs, returning rows, and conflict-update caveats in Drizzql.
permalink: /database-and-execution/postgresql/
status: supported
toc: true
---

PostgreSQL uses `Dialects.POSTGRESQL`. The repository's tested pair is
`postgres:17.12` with `org.postgresql:postgresql:42.7.5`.

## Dialect capabilities

| Behavior | PostgreSQL |
| --- | --- |
| Identifier quoting | Double quotes |
| Pagination | `LIMIT ? OFFSET ?` |
| `INSERT`/`UPDATE`/`DELETE RETURNING` | Supported |
| JDBC generated keys | Supported |
| Conflict syntax | `ON CONFLICT` |
| Conflict update target | Required |
| Relation bind budget | 32,767 |

The bind budget is Drizzql's hard-coded batching limit for relation loads. It
does not inspect server or driver settings and is not a general validator for
arbitrary SQL rendered outside the relation loader.

## Tables used by the TCK

The PostgreSQL TCK uses storage that matches Drizzql's built-in codecs:

```sql
CREATE TABLE compat_tasks (
  id BIGSERIAL PRIMARY KEY,
  title TEXT NOT NULL,
  status TEXT NOT NULL,
  external_id UUID NOT NULL,
  created_at TIMESTAMPTZ NOT NULL
);
```

`generatedBigintColumn("id")` tells a repository that it should omit the
generated value on insert. It does not create `BIGSERIAL`; apply that DDL in a
migration or with reviewed, explicit SQL.

## Returned rows and generated keys

Repository inserts can return a complete entity:

```java
Task created = tasks.insert(input).returning();
```

Query objects can also use `returning(...)` for inserts, updates, and deletes.
For a single inserted identity value, `generatedKey()` remains available.
Returned rows and generated-key retrieval are explicit alternatives and cannot
be requested by one insert.

## Conflict updates

Use an explicit target for a PostgreSQL conflict update:

```java
ConflictUpdate change = ConflictUpdate.target(Tasks.ID)
        .set(Tasks.TITLE, Tasks.TITLE.excluded());

Task saved = tasks.insert(input)
        .onConflictDoUpdate(change)
        .returning();
```

`ON CONFLICT DO NOTHING` is also supported. A conflict update can include a
`where(...)` condition; the renderer emits PostgreSQL's `excluded."column"`
references for `Column.excluded()`.

Drizzql chooses conflict syntax from the dialect. Do not call
`onDuplicateKeyUpdate(...)` for PostgreSQL.

## Native values

- `UUID` uses `setObject(..., UUID)` and reads with `getObject(..., UUID.class)`.
- `Instant` is bound as a UTC `OffsetDateTime` and read from a JDBC timestamp.
- Enum values use their `Enum.name()` in the supported text representation.
- `String` plus a `jsonbColumn(...)` is bound with JDBC type `Types.OTHER`.

Drizzql's JSONB codec is PostgreSQL-specific. It transports a JSON string; it
does not parse or validate JSON or turn the value into an object graph.

## Engine caveats

The renderer quotes identifiers and emits the selected join type. PostgreSQL is
the full reference dialect for `RETURNING`, `FULL JOIN`, native UUID, and JSONB
behavior, but the library does not inspect existing table definitions or verify
that a column has the expected physical type before execution.

Page long relationship graphs explicitly if a stable snapshot is required; a
collection of separately executed root/relationship queries is not an implicit
transaction.
