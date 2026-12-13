---
layout: docs
title: Benchmarks
description: Reproduce the current SQLite todo benchmark and interpret its actual timing and resource methodology.
permalink: /reference/benchmarks/
status: limited
toc: true
---

## Support boundary

- **Supported:** the checked-in benchmark runner, documented options, workload checks, and reported metadata.
- **Limited:** these are exploratory single-process measurements, not statistical microbenchmarks or portable product rankings.
- **Unsupported:** claiming a fixed performance result, extrapolating the SQLite workload to every database/application, or publishing made-up benchmark numbers.

## Compared workloads

The module compares:

- Drizzql repositories and record mapping;
- Hibernate `Session`;
- JPA using Hibernate as its provider;
- MyBatis;
- Spring `JdbcTemplate`.

Hibernate Session and JPA are not independent ORM implementations: the JPA
workload also uses Hibernate. MyBatis and `JdbcTemplate` execute handwritten
SQL.

The current module pins Hibernate `6.6.29.Final`, MyBatis `3.5.19`, SQLite JDBC
`3.49.1.0`, and Drizzql `0.1.0-SNAPSHOT`. Spring components come from the
Spring Boot `3.4.4` dependency platform.

## Run

Build from the repository root:

```bash
./mvnw -pl drizzql-benchmarks -am package
```

Run the shaded executable:

```bash
java -Xmx4g \
  -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar
```

Default arguments are:

- sizes: `100000`, `500000`, `1000000`;
- transaction batch size: `1000`;
- warmup rows per engine: `1000`;
- measured runs: `1`;
- resource metrics: off.

A smaller repeatable run is:

```bash
java -Xmx4g \
  -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar \
  --sizes=1000,10000 \
  --batch-size=1000 \
  --warmup=1000 \
  --runs=3 \
  --resources
```

Options:

| Option | Validation |
|---|---|
| `--sizes=N,N` | One or more positive integers |
| `--batch-size=N` | Positive integer |
| `--warmup=N` | Nonnegative integer; `0` disables warmup |
| `--runs=N` | Positive integer |
| `--resources` | No value |

## Workload

Every implementation receives a fresh file-backed SQLite database with:

```sql
CREATE TABLE todos (
  id INTEGER PRIMARY KEY,
  title TEXT NOT NULL,
  completed INTEGER NOT NULL
)
```

For each size and measured run, the implementation performs:

1. insert every assigned ID with title `todo-{id}` and `completed=false`;
2. update every row by ID to `completed=true`;
3. materialize every row ordered by ID and validate each row;
4. find every ID individually and validate each row;
5. delete every ID individually.

Insert, update, lookup, and delete use transactions with the same maximum
batch size. The Drizzql path uses ordinary repository operations inside
explicit transactions. Repeating statements can use the transaction-scoped
prepared-statement caches.

ORM persistence contexts are closed at transaction boundaries. Hibernate/JPA
use bulk HQL/JPQL update and delete by ID and do not first load an entity.
Their JDBC batching, second-level cache, and query cache are disabled.

JDBC APIs may still prepare, cache, or execute statements differently. The
benchmark measures their full API path; it does not force identical SQL or
identical internal driver behavior.

## Timed interval

The measured timer includes:

- query building and mapping code;
- JDBC execution;
- row-by-row correctness checks;
- transaction begin/commit and connection work where the operation uses it.

It excludes:

- schema creation;
- warmup;
- ORM startup and workload construction;
- aggregate database verification after insert, update, and delete;
- cleanup;
- printing.

All cases use SQLite `journal_mode=DELETE` and `synchronous=FULL`.

The list operation returns the complete list in one query. Per-row timing for
that operation is a normalized throughput value, not list request latency or a
percentile.

## Resource columns

`--resources` adds:

- process CPU percent, where one logical processor is 100%;
- peak additional JVM-managed heap and non-heap memory above the operation's
  starting pools;
- GPU as `N/A`, because this workload does not invoke a GPU.

The CPU percentage can exceed 100% for multithreaded runtime or driver work.
Native SQLite and driver memory are not included in JVM-managed memory.
Resource sampling is opt-in to avoid adding measurement calls to the default
timing mode.

## Interpretation

Run repeated trials on a controlled machine. A single run has no confidence
interval, and execution order, JIT compilation, garbage collection, filesystem
cache state, and competing activity affect results.

The runner prints Java version, operating system and architecture, processor
count, maximum heap, SQLite driver, Hibernate version, batch size, warmup, and
run count. Preserve that metadata with any result.

`QueryLogger` metrics are different. Logger duration covers one Drizzql JDBC
path, including mapping and statement closure, but excludes transaction commit
and connection acquisition.

No benchmark result is asserted as correct product documentation. Reproduce
the command and publish the actual environment and output when discussing a
measurement.
