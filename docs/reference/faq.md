---
layout: docs
title: FAQ
description: Concise answers about Drizzql scope, repositories, transactions, dialects, relations, migrations, and performance.
permalink: /reference/faq/
status: supported
toc: true
---

## Support boundary

- **Supported:** these answers describe the current public source, tests, and pinned compatibility profiles.
- **Limited:** a future release can expand or break a `0.1.0-SNAPSHOT` surface.
- **Unsupported:** interpreting Drizzql as a full ORM, migration engine, or arbitrary SQL fragment builder.

## Is Drizzql an ORM?

No. It provides typed schemas, immutable SQL query objects, concrete entity
repositories, thin JDBC execution, and explicit relation loading. It has no
persistence context, dirty tracking, lazy loading, cascade persistence, or
identity-map guarantees.

## Are repositories interfaces?

No. Define a concrete class that directly extends
`DrizzqlRepository<T>`, then supply a `Drizzql` instance and table/mapping.
Spring `@Repository` is optional application annotation, not a generated
repository interface mechanism.

## Which entity types can a repository map?

Records and JavaBeans are supported. Records map through their canonical
components. Beans need a no-argument constructor, getters, and setters.
All table columns and entity properties must match, be explicitly mapped, or be
explicitly ignored.

Projection `.list(SomeDto.class)` uses record mapping.

## Can Drizzql generate and apply database migrations?

`drizzql-kit` can generate conservative SQL plans and perform read-only drift
checks. It does not apply migration SQL or manage history. Commit reviewed SQL
to Flyway or another runner, apply it in the deployment workflow, and verify
data survival.

## Which databases are supported?

The pinned compatibility profiles are:

- PostgreSQL with `postgres:17.12` and PostgreSQL JDBC `42.7.5`;
- MySQL 8.4 with `mysql:8.4.13` and Connector/J `9.2.0`;
- SQLite embedded by Xerial JDBC `3.49.1.0`.

Other products, versions, and drivers are not covered by this matrix.

## Why does MySQL not have `returning()`?

The MySQL 8.4 dialect profile has `supportsReturnedRows=false`, so render fails
before a write. Use an affected count or the one-row JDBC generated-key path.

## Does an insert mutate the input entity with its generated ID?

No. A repository `returning()` constructs a new mapped entity. `generatedKey()`
returns the key. The input object is not tracked or changed.

## Are repository methods automatically transactional?

No. Each top-level operation owns one connection acquisition and release. Use
`db.transaction(...)` for standalone atomic work, or an enclosing
`@Transactional` method with the Spring starter.

## Can relation loading cause N+1 queries?

The explicit relation loader batches distinct keys per edge. A single fitting
edge is one child SELECT for the root set, and a bind budget can split it into
multiple edge batches. It does not issue one query per parent as a fallback.

Relations do not lazy load later, and a multi-statement graph still needs an
appropriate transaction for a stable snapshot.

## How large can an `IN` list be?

Ordinary `IN` lists are not automatically split. Relation batching is split by
the profile's bind limit and an optional lower `RelationOptions` budget.
Application code must chunk ordinary `IN` and multi-row statement workloads.

## Is there a raw SQL builder?

No raw-fragment builder is exposed. Use JDBC or another database API at a
deliberate integration boundary when the current typed SQL surface does not
express the statement.

## Are aggregates, grouping, subqueries, or `DISTINCT` supported?

No builder contract is documented for those features. Do not construct SQL by
concatenating text around Drizzql query objects. Use a reviewed external query
path or extend and test Drizzql's source-level SQL model.

Right joins are available through `rightJoin(...)`; `FULL JOIN` remains
database-dependent.

## Does query logging include commit time?

No. Completion timing includes JDBC preparation, bind, execution, fetch,
mapping, and statement/result closure. It excludes rendering, acquisition,
commit/rollback, and logger callbacks. `success` is not a transaction-commit
guarantee.

## Are binds safe to log?

No, not by default. `Bind` values can contain secrets and personal data.
Redact or avoid bind-value logging and protect any diagnostic storage.

## Can I add custom value types?

`JdbcCodec<T>` and `CodecRegistry.withCodec(...)` are the runtime extension
points. A codec alone does not create a public `Table` column factory or a new
SQL expression. The schema reference still needs a corresponding `Column<T>`.

## Is there a published benchmark result?

No fixed result is asserted in the documentation. The checked-in benchmark
defines a reproducible SQLite workload and asks users to publish the actual
environment and repeated-run output.

See [public API](public-api.md), [compatibility](compatibility.md), and
[common pitfalls](../advanced/common-pitfalls.md).
