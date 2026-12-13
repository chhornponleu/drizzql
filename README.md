# Drizzql

Drizzql is a Java 21 library for typed schema declarations, SQL building, thin
JDBC execution, and explicit batched relationship loading.

## Documentation

Start with the [documentation site](docs/getting-started/overview.md):

- [Get started](docs/getting-started/quickstart.md)
- [Schema](docs/schema/tables-and-columns.md)
- [Repository](docs/repositories/define-a-repository.md)
- [Query builder](docs/query-builder/select.md)
- [Relations](docs/relations/define-relationships.md)
- [Database and execution](docs/database-and-execution/jdbc-and-datasource.md)
- [Migrations](docs/migrations/overview.md)

The `docs/` directory is a custom Jekyll/vanilla JavaScript site with
build-time Pagefind search. `.github/workflows/docs.yml` builds and deploys the
generated Pages artifact.

## Build

```bash
./mvnw test
```

The default suite runs unit, compilation, renderer, and SQLite tests. Real
PostgreSQL and MySQL compatibility checks are isolated behind the
`compatibility` Maven profile.

## First repository

```java
final class Tasks extends Table {
    static final Tasks TABLE = new Tasks();
    static final ComparableColumn<Long> ID = TABLE.id;
    static final StringColumn TITLE = TABLE.title;
    static final Key PRIMARY_KEY = TABLE.key;

    private final ComparableColumn<Long> id;
    private final StringColumn title;
    private final Key key;

    Tasks() {
        super("tasks");
        id = generatedBigintColumn("id");
        title = varcharColumn("title", false);
        key = primaryKey(id);
    }
}

record Task(long id, String title) {}

final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}

TaskRepository tasks = new TaskRepository(db);
Task created = tasks.insert(new Task(0, "Release")).returning();
List<Task> page = tasks.select()
        .where(Tasks.TITLE.like("release%"))
        .orderBy(Tasks.ID.asc())
        .list();
```

`Tasks.ID.like(...)` and assignment of a `String` to `Tasks.ID` fail Java
compilation. Query-object execution and rendering remain available for advanced
SQL. See [the repository guide](docs/repositories/define-a-repository.md) and
`quickstarts/core`.

## Modules

- `drizzql-core` contains the public schema, repository, query, JDBC, mapping,
  codec, and relation APIs.
- `drizzql-spring-boot-starter` integrates with Spring-managed transactions.
- `drizzql-kit` provides migration generation and read-only schema drift checks.
- `drizzql-tests` contains engine fixtures and the shared compatibility TCK.
- `drizzql-demo-core` and `drizzql-demo-spring` consume only published module
  boundaries.
- `drizzql-benchmarks` compares SQLite todo workloads using Drizzql, Hibernate
  Session, JPA, MyBatis, and Spring JdbcTemplate. See its [benchmark guide](drizzql-benchmarks/README.md).

Only pinned database and driver combinations that pass the compatibility suite
are valid release combinations. See [the compatibility matrix](docs/compatibility.md).

## Release validation

```bash
./mvnw verify
./mvnw -Pcompatibility -pl drizzql-tests,drizzql-demo-spring -am verify
./mvnw install -DskipTests
./mvnw -f quickstarts/core/pom.xml verify
```

The compatibility command requires a running Docker-compatible Testcontainers
runtime. CI is configured with pinned Java 21, PostgreSQL 17.12, MySQL 8.4.13, and
driver/container versions managed by the parent POM.

Maintainers: see the [Maven Central release guide](docs/RELEASING.md) for
namespace setup, signing, tag-triggered staging, and manual publication.
