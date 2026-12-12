# SQLite todo benchmark

Compare Drizzql, Hibernate `Session`, JPA `EntityManager`, MyBatis and Spring JdbcTemplate.
JPA is an API specification, not a standalone database implementation: this
benchmark uses Hibernate as its JPA provider, so the two ORM results are not
independent implementations.

## Run

Use Java 21 and the Maven wrapper from the repository root:

```bash
./mvnw -pl drizzql-benchmarks -am package
java -Xmx4g -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar
```

By default, the runner measures 100,000, 500,000, and 1,000,000 rows, with
1,000 warmup rows per API, 1,000 rows per transaction, and one measured run.
This can take substantial time and memory, especially for the million-row
list operation. Each case creates and removes its own temporary SQLite database.
Use smaller inputs for a smoke run, or request multiple measured runs:

```bash
java -Xmx4g -jar drizzql-benchmarks/target/drizzql-benchmarks-0.1.0-SNAPSHOT.jar \
  --sizes=1000,10000 --batch-size=1000 --warmup=1000 --runs=2
```

All sizes, the transaction batch size, and the number of runs must be positive;
`--warmup=0` disables warmup. Rows in the output report wall-clock seconds,
derived average microseconds **per row**, and rows per second. A list is one
query returning all rows, not one query per row; the per-row number is not
request latency or a percentile.

Add `--resources` to include process CPU and peak JVM-managed memory columns.
CPU uses one logical processor as 100%, so multithreaded work can exceed 100%.
Peak JVM memory is the additional space above the operation's starting usage,
computed from the heap and non-heap memory pool peaks; it excludes native
SQLite/driver allocations.
These workloads do not use a GPU, so that column is explicitly `N/A`.
The resource option is opt-in so its management calls do not affect the
default timing comparison.

## Workload

Each API starts from the same `todos(id, title, completed)` schema and assigned
IDs. For each size and run, it performs the following operations in order:

1. Insert every todo with a unique ID, `todo-{id}` title, and `completed=false`.
2. Update each todo by primary key to `completed=true`.
3. Materialize all todos ordered by ID, checking every row.
4. Look up every ID individually and check the returned row.
5. Delete each todo individually by ID.

Insert, update, lookup, and delete use transactions of the same maximum size.
ORM persistence contexts are closed at each transaction boundary. Drizzql uses
its repository builders and record mapping, and reuses up to 16 normal and 16
generated-key prepared statements within each transaction callback. It closes
those statements before releasing the transaction connection; standalone
operations do not retain statements. Hibernate and JPA materialize entities
and use bulk HQL/JPQL mutations by ID for update and delete without first
loading an entity. JDBC batching and Hibernate's second-level/query caches are
disabled. The APIs may still prepare, cache, or execute statements
differently; this measures their full API paths, not identical JDBC code.

The timer includes query building, execution, mapping, per-row correctness checks,
and transaction begin/commit/connection work. Separate database aggregate checks,
schema setup, warmup, ORM startup, and cleanup are outside the measured times.
All cases use file-backed SQLite with `journal_mode=DELETE` and
`synchronous=FULL`; no pre-existing database is modified. Versions, JVM, OS,
processor count, heap, and workload settings print above the table.

These are exploratory, single-process measurements, not JMH results. A single
run has no statistical confidence interval; execution order, JIT compilation,
garbage collection, filesystem caches, and competing machine activity affect
the results. Use repeated runs and a controlled machine before drawing
performance conclusions. Query logger timing is different: it measures
individual JDBC execution paths, not the complete workload and commits.
