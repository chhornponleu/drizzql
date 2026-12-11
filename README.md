# Drizzql

Drizzql is a Java 21 library for typed schema declarations, SQL building, thin
JDBC execution, and explicit batched relationship loading.

## Documentation

Start with the [usage guide](docs/usage/README.md):

- [Get started](docs/usage/get-started.md)
- [Schema](docs/usage/schema.md)
- [Relations](docs/usage/relations.md)
- [Database connections](docs/usage/database-connections.md)
- [Query data](docs/usage/query-data.md)
- [Migration](docs/usage/migration.md)

The `docs/` directory is also configured as a GitHub Pages source. In the
repository Pages settings, deploy from the default branch and the `/docs`
folder.

## Build

```bash
./mvnw test
```

The default suite runs unit, compilation, renderer, and SQLite tests. Real
PostgreSQL and MySQL compatibility checks are isolated behind the
`compatibility` Maven profile.

## First typed query

```java
final class Tasks extends Table {
    static final Tasks TASKS = new Tasks();
    static final ComparableColumn<Long> ID = TASKS.id;
    static final StringColumn TITLE = TASKS.title;

    private final ComparableColumn<Long> id;
    private final StringColumn title;

    Tasks() {
        super("tasks");
        id = bigintColumn("id", false);
        title = varcharColumn("title", false);
    }
}

RenderedQuery query = Select.from(Tasks.TASKS)
        .select(Tasks.ID, Tasks.TITLE)
        .where(Tasks.TITLE.like("release%"))
        .render(Dialects.SQLITE);
```

`Tasks.ID.like(...)` and assignment of a `String` to `Tasks.ID` fail Java
compilation. `RenderedQuery` contains SQL and ordered, typed bind descriptors.
See `quickstarts/core` for a standalone consumer POM that depends only on
`drizzql-core`.

## Modules

- `drizzql-core` contains the public schema, query, JDBC, mapping, codec, and
  relation APIs.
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
# drizzql
