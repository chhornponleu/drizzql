---
layout: docs
title: Changelog
description: Source-based changelog for the unreleased Drizzql 0.1.0-SNAPSHOT.
permalink: /reference/changelog/
status: supported
toc: true
---

## Support boundary

- **Supported:** the features represented by the current source and its verification suites.
- **Limited:** the repository has no release tag; entries below describe `0.1.0-SNAPSHOT` rather than a published release.
- **Unsupported:** treating this unreleased snapshot or documentation claims as a semantic-version or binary-compatibility guarantee.

## 0.1.0-SNAPSHOT

### Added

- Java 21 typed schema declarations for tables, columns, keys, foreign keys,
  aliases, generated values, defaults, and relationships.
- Immutable SELECT, INSERT, UPDATE, and DELETE query objects with ordered typed
  binds and dialect rendering.
- Concrete `DrizzqlRepository<T>` builders for record and JavaBean entity
  CRUD, batches, returned rows, generated keys, projections, and relations.
- Thin JDBC execution with one explicit connection ownership boundary and
  checked transaction/savepoint behavior.
- `JdbcCodec<T>` and `CodecRegistry` extension points with built-in enum, UUID,
  `Instant`, JSONB, and basic-value conversion.
- `QueryLogger` callbacks for rendered SQL, typed binds, elapsed time, and
  operation success.
- Explicit one-to-many, many-to-one, and many-to-many relation loading with
  composite keys, deduplicated batched lookup, result assembly, and bind
  budgets.
- Spring Boot `3.4.4` auto-configuration for a `Drizzql` bean, DataSource
  selection, dialect discovery, and transaction-managed connections.
- `drizzql-kit` schema generation, read-only drift checks, review items, and
  the `SchemaKitCli` entry point.
- Pinned SQLite, PostgreSQL `17.12`, and MySQL `8.4.13` compatibility
  profiles and a shared engine TCK.
- A file-backed SQLite workload comparing Drizzql with Hibernate Session,
  JPA/Hibernate, MyBatis, and Spring `JdbcTemplate`, with optional process CPU
  and JVM-managed memory columns.

### Changed

- Top-level table-first select/insert/update/delete wrappers are not part of
  the current core API. Entity CRUD uses `DrizzqlRepository<T>`; advanced
  execution uses explicit query objects.
- Transaction scopes use an access-ordered prepared-statement cache limited to
  16 normal and 16 generated-key statements per operation cache.
- Query completion metrics include row mapping and resource closure but exclude
  rendering, acquisition, commit/rollback, and logger callbacks.
- Repository relation results remain explicit and immutable rather than
  mutating roots or activating lazy fields.

### Limited

- Schema Kit emits conservative create-table, nullable-column, and index SQL;
  destructive and ambiguous structural changes remain review items.
- The benchmark is exploratory and single-process, with no fixed result or
  statistical confidence interval.
- Returned rows differ by dialect; MySQL uses the separate single-generated-key
  path.

### Not included

- interface-generated repositories;
- ORM dirty tracking, lazy loading, cascades, or identity management;
- aggregates, grouping, having, subqueries, raw builders, or `DISTINCT`;
- automatic migration application or migration-history tracking;
- streaming/reactive query execution.

No earlier release tags are present in the repository at this snapshot.
Update this page only from shipped or explicitly snapshot-approved source
behavior.
