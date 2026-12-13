---
layout: docs
title: Testing
description: Test Drizzql repositories with SQLite, Testcontainers, Spring Boot, compatibility TCKs, and migration fixtures.
permalink: /integrations/testing/
status: supported
toc: true
---

Use the same JDBC path as production. Drizzql's tests do not require mocks of
the repository internals; a small driver-backed database exercises rendering,
binding, mapping, and cleanup together.

## Fast local tests with SQLite

Use a file under JUnit's temporary directory:

```java
@TempDir
Path directory;

@Test
void createsTask() throws Exception {
    SQLiteDataSource dataSource = new SQLiteDataSource();
    dataSource.setUrl("jdbc:sqlite:" + directory.resolve("test.sqlite"));
    dataSource.setEnforceForeignKeys(true);

    Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
    TaskRepository tasks = new TaskRepository(db);
    Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration/sqlite")
            .load()
            .migrate();

    Task created = tasks.insert(new Task(0, "test")).returning();
    assertEquals("test", tasks.findByKey(created.id()).orElseThrow().title());
}
```

Prefer file-backed SQLite to `:memory:` because Drizzql can acquire a new
connection for each standalone operation.

Apply production Flyway migrations rather than creating a second, approximate
test schema. The demos migrate their temporary databases before constructing
repositories.

## Spring Boot tests

The Spring demo uses `@SpringBootTest` and injects the same repositories and
services as production. For PostgreSQL, Testcontainers supplies dynamic
datasource properties:

```java
static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:17.12");

@DynamicPropertySource
static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
}
```

Activate the appropriate Spring profile for Flyway locations and
`drizzql.dialect`. Use the test's configured transaction manager when verifying
rollback with `JdbcTemplate`.

## Compatibility TCKs

The repository's normal suite runs:

```bash
./mvnw test
```

Enable the external PostgreSQL/MySQL and Spring compatibility tests with:

```bash
./mvnw -Pcompatibility -pl drizzql-tests,drizzql-demo-spring -am verify
```

The Testcontainers classes use:

- `postgres:17.12` and PostgreSQL JDBC `42.7.5`;
- `mysql:8.4.13` and MySQL Connector/J `9.2.0`.

The shared TCK covers CRUD, codecs, generated keys/returned rows, batch counts,
multi-row and conflict inserts, rollback, cleanup, and relation statement
counts.

The documentation fixture is a standalone consumer of the staged core:

```bash
./mvnw -pl drizzql-core -am -DskipTests install
./mvnw -f docs/examples/pom.xml test
```

Its schema and repositories are the canonical project/task graph used across
the documentation. It runs repository CRUD, generated/default behavior,
relation assembly, and dialect capability failures on SQLite.

## Existing local engines

Set `DRIZZQL_POSTGRES_URL` or `DRIZZQL_MYSQL_URL` to run the corresponding local
TCK instead of its Testcontainers variant. Optional credentials are read from:

- `DRIZZQL_POSTGRES_USER` and `DRIZZQL_POSTGRES_PASSWORD`;
- `DRIZZQL_MYSQL_USER` and `DRIZZQL_MYSQL_PASSWORD`.

The Spring PostgreSQL suite additionally recognizes
`DRIZZQL_SPRING_POSTGRES_URL`, with matching `DRIZZQL_SPRING_POSTGRES_USER` and
`DRIZZQL_SPRING_POSTGRES_PASSWORD`; it can fall back to the core PostgreSQL
credential variables.

## Assertions worth keeping

- generated and returned values match the dialect contract;
- rollbacks remove writes made through Drizzql and `JdbcTemplate`;
- record/bean nullability matches the schema;
- relation graphs do not cross tenant keys;
- one relation uses a bounded number of statements for many roots;
- a generated migration followed by a drift check reaches an empty diff;
- failed mappers or SQL do not leak connections.

The benchmark module is not a JMH suite and should be treated as an exploratory
workload, not as a CI correctness test. Its small test exercises all operations
and verifies temporary-database cleanup.
