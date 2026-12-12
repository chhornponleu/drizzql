---
layout: default
title: Usage guide
permalink: /usage/
---

# Drizzql usage guide

Drizzql is a Java 21 library for typed schema declarations, entity
repositories, SQL rendering, JDBC execution, record/Bean mapping, and explicit
relationship loading.

## Start here

- [Get started](get-started.md): declare one schema and execute repository
  CRUD with a real `DataSource`.
- [Schema](schema.md): columns, storage types, nullability, composite keys,
  foreign keys, and aliases.
- [Repository](repository.md): record/Bean mapping, CRUD, batches, conflicts,
  returning, projections, transactions, and relation loading.
- [Relations](relations.md): batched one-to-many, many-to-one, and many-to-many
  loading with deterministic assembly.
- [Database connections](database-connections.md): standalone ownership,
  transactions, savepoints, and Spring integration.
- [Query data](query-data.md): advanced immutable query-object execution,
  conditions, projections, rendering, batches, and custom mapping.
- [Migration](migration.md): generation, review items, Flyway application, and
  read-only drift checks.

The
[standalone demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-core)
and
[Spring demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-spring)
are complete consumers of the public API.
