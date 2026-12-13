---
layout: docs
title: Performance
description: Use Drizzql transaction caching, JDBC batches, projections, and measured workloads without assuming synthetic gains.
permalink: /advanced/performance/
status: limited
toc: true
---

## Support boundary

- **Supported:** transaction statement caching, JDBC batches, batched relations, typed projections, and query-completion timing.
- **Limited:** performance depends on the database, driver, indexes, transaction shape, workload, and JVM; Drizzql publishes no universal speed claim.
- **Unsupported:** asynchronous execution, streaming large result sets, or relying on unpublished benchmark results as a release guarantee.

## Start with the SQL shape

Query composition is inexpensive compared with many database round trips, but
row volume and SQL cardinality still determine most workloads:

- Project only columns the mapper or response needs.
- Add deterministic pagination before materializing a large `List`.
- Preserve useful database indexes for complete tenant/key filters.
- Use one uniform update with an `IN` condition when appropriate instead of
  many different updates.
- Avoid loading a relation graph that the response immediately discards.

Drizzql does not create indexes or infer which query needs one.

## Statement caching

Each top-level operation prepares a statement, uses it, and closes it.

Inside `db.transaction(...)` or a Spring-managed Drizzql transaction,
`JdbcOperations` uses access-ordered caches of at most:

- 16 normal prepared statements; and
- 16 generated-key prepared statements.

The cache is scoped to that transaction handle. `JdbcTransaction.close()`
closes every cached statement before the connection is released. Repeating a
SQL shape inside one transaction can therefore reuse a statement without
retaining it after the transaction.

This cache is not a connection-pool or global prepared-statement cache.
Nested savepoint transactions create their own operation cache while sharing
the connection.

## JDBC batches

`insertBatch(...)` and `updateBatch(...)` preserve input order and return
one count per query. Consecutive queries with the same SQL and bind types share
one JDBC batch statement. A shape change starts another `executeBatch()`.

```java
int[] counts = tasks.insertBatch(incoming).execute();
```

A JDBC batch is not an atomic transaction by itself. Wrap the chunk when
all-or-nothing behavior is required:

```java
db.transaction(tx ->
        tasks.using(tx).insertBatch(incoming).execute());
```

Batch operations reject returned-row and generated-key requests before a
write. Do not enable `returning()` or `generatedKey()` on a batch query.

## Multi-row insert versus batch

Use `insertAll(...)` when every entity has the same included columns and a
single multi-value statement is desirable:

```java
List<Task> created = tasks.insertAll(incoming).returning();
```

Use `insertBatch(...)` when generated/default omission can differ by entity.
JDBC batches use one prepared operation per entity and preserve one ordered
count for each entity.

Neither form automatically chooses a chunk size or protects an arbitrary
multi-row SQL statement from a driver or dialect bind limit.

## Relation loading

An explicit relation edge is batched across distinct full keys rather than
issued per parent. The statement contract is:

- one root SELECT;
- one child SELECT per relation edge, when all keys fit;
- additional child SELECTs when a bind budget splits the keys;
- no child SELECT when no distinct, non-null keys exist.

Relations assemble an explicit `RelationResult`; they do not mutate entities,
perform lazy loads, or track a persistence context. A transaction can make the
multi-statement graph share an isolation boundary, but Drizzql does not change
the database's isolation level.

## Timing

For measurement, use `QueryLogger.onCompletion(...)`. Its
`elapsedNanos()` includes JDBC preparation, bind, execution, fetching, mapping,
and resource closure. It excludes rendering, connection acquisition,
commit/rollback, and logger execution.

Do not compare logger metrics with end-to-end request latency or benchmark
times as if they had the same scope.

## Measure before tuning

The repository includes a reproducible SQLite comparison harness. Run it with
repeated trials on a controlled machine:

```bash
./mvnw -pl drizzql-benchmarks -am package
java -Xmx4g \
  -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar \
  --sizes=1000,10000 \
  --batch-size=1000 \
  --warmup=1000 \
  --runs=3
```

The harness does not publish a fixed result. It prints its Java, operating
system, processor, heap, driver, and workload settings with each run. See
[benchmarks](../reference/benchmarks.md).
