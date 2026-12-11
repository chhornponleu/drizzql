---
layout: default
title: Benchmarks
permalink: /benchmarks/
---

# SQLite todo benchmark

The benchmark compares Drizzql, Hibernate `Session`, JPA backed by Hibernate,
MyBatis, and Spring JdbcTemplate on the same file-backed SQLite workload.

It measures:

- insert;
- update by primary key;
- list-all with row checks;
- individual lookup by primary key;
- delete by primary key.

Default sizes are 100,000, 500,000, and 1,000,000 rows. Use `--resources` to add
process CPU and peak additional JVM-managed memory columns. GPU is reported as
`N/A` because this workload is CPU- and storage-bound and does not invoke a GPU.

```bash
./mvnw -pl drizzql-benchmarks -am package
java -Xmx4g \
  -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar \
  --sizes=100000 \
  --resources
```

Resource collection is opt-in so the default timing comparison remains stable.
Peak memory describes JVM-managed allocations above the operation baseline and
excludes native SQLite and driver allocations.

These are exploratory single-process measurements, not JMH microbenchmarks.
Run repeated trials on a controlled machine before drawing performance
conclusions.

See the
[complete benchmark guide](https://github.com/chhornponleu/drizzql/blob/main/drizzql-benchmarks/README.md)
for workload fairness, transaction behavior, and command options.
