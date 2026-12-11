---
layout: default
title: Usage guide
permalink: /usage/
---

# Drizzql usage guide

Drizzql is a Java 21 library for typed schema declarations, SQL rendering,
JDBC execution, record mapping, and explicit relationship loading.

## Start here

- [Get started](get-started.md): declare one table, render a query, and execute
  it with a real `DataSource`.
- [Schema](schema.md): columns, storage types, nullability, composite keys,
  foreign keys, and aliases.
- [Relations](relations.md): batched one-to-many, many-to-one, and many-to-many
  loading with deterministic assembly.
- [Database connections](database-connections.md): standalone ownership,
  transactions, savepoints, and Spring integration.
- [Query data](query-data.md): select, insert, update, delete, conditions,
  ordering, pagination, rows, and records.
- [Migration](migration.md): generation, review items, Flyway application, and
  read-only drift checks.

The
[standalone demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-core)
and
[Spring demo](https://github.com/chhornponleu/drizzql/tree/main/drizzql-demo-spring)
are complete consumers of the public API.
