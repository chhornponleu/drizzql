---
layout: docs
title: Spring Boot
description: Enable the Drizzql Spring Boot starter, configure dialect and DataSource selection, and participate in Spring transactions.
permalink: /integrations/spring-boot/
status: supported
toc: true
---

The `drizzql-spring-boot-starter` provides a Spring-managed `Drizzql` bean for
the repository's Java 21 and Spring Boot 3.4.4 baseline.

## Dependencies

For Maven:

```xml
<dependency>
  <groupId>io.github.chhornponleu</groupId>
  <artifactId>drizzql-spring-boot-starter</artifactId>
  <version>0.1.1</version>
</dependency>
```

Also include Spring JDBC or the Boot JDBC starter, a supported driver, and a
transaction manager. The demo uses:

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-jdbc</artifactId>
</dependency>
```

The starter transitively includes `drizzql-core`.

## Auto-configuration conditions

The auto-configuration creates a `SpringManagedDrizzql` only when:

- `Drizzql` and `DataSource` classes are present;
- a `DataSource` bean exists;
- a `PlatformTransactionManager` bean exists; and
- no user `Drizzql` bean already exists.

It runs after Boot's `DataSourceAutoConfiguration` and
`DataSourceTransactionManagerAutoConfiguration`.

If there is one `DataSource`, Drizzql selects it. If there are multiple, set
`drizzql.data-source` to the bean name. An unknown bean name follows normal
Spring bean lookup failure.

## Properties

```yaml
drizzql:
  dialect: postgresql
  data-source: primaryDataSource
```

`drizzql.dialect` accepts:

| Dialect | Accepted values |
| --- | --- |
| PostgreSQL | `postgresql`, `postgres`, `pg` |
| MySQL 8.4 | `mysql`, `mysql8`, `mysql_84`, `mysql-8.4` |
| SQLite | `sqlite` |

When `dialect` is absent, Drizzql reads JDBC `DatabaseMetaData`. It recognizes
product names containing PostgreSQL, MySQL/MariaDB, or SQLite. Explicit
configuration is preferable for supported-environment guarantees and avoids a
startup metadata connection.

The starter defines no pool, URL, username, or password properties; configure
those with Spring Boot's `spring.datasource` settings.

## Repositories and transactions

Inject `Drizzql` into normal Spring components:

```java
@Repository
public final class TaskRepository extends DrizzqlRepository<Task> {
    public TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}
```

Repository operations participate in `@Transactional`:

```java
@Transactional
public Task createTask(CreateTask command) {
    Task task = tasks.insert(command.toTask()).returning();
    jdbc.update("INSERT INTO audit_log(message) VALUES (?)", "created");
    return task;
}
```

`SpringManagedDrizzql` uses `DataSourceUtils` to obtain and release its
connection. With the same `DataSource`, Drizzql and `JdbcTemplate` can share the
Spring transaction.

## Multiple data sources

The starter auto-configures **one** `Drizzql` bean. With several data sources,
`drizzql.data-source` selects one bean at startup; it is not a runtime switch.
The injected transaction manager must manage that same data source. If several
transaction managers exist, Spring must be able to select the matching one
(for example, make it `@Primary`). Selecting a data source by name does not
automatically select its transaction manager.

### Bind repositories to different databases

For fixed per-repository binding, define a `SpringManagedDrizzql` and a
transaction manager for each data source. The following configuration assumes
the application has already defined `projectsDataSource` and `usersDataSource`
beans, and that both connect to PostgreSQL:

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.spring.SpringConnectionManager;
import dev.drizzql.spring.SpringManagedDrizzql;
import dev.drizzql.sql.Dialects;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
class DatabaseConfiguration {
    @Bean
    PlatformTransactionManager projectsTxManager(
            @Qualifier("projectsDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    PlatformTransactionManager usersTxManager(
            @Qualifier("usersDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean
    Drizzql projectsDb(
            @Qualifier("projectsDataSource") DataSource dataSource,
            @Qualifier("projectsTxManager") PlatformTransactionManager txManager) {
        return new SpringManagedDrizzql(
                new SpringConnectionManager(dataSource), Dialects.POSTGRESQL, txManager);
    }

    @Bean
    Drizzql usersDb(
            @Qualifier("usersDataSource") DataSource dataSource,
            @Qualifier("usersTxManager") PlatformTransactionManager txManager) {
        return new SpringManagedDrizzql(
                new SpringConnectionManager(dataSource), Dialects.POSTGRESQL, txManager);
    }
}
```

Select each database by qualifier in its repository. For example, using the
shared [example schema](../getting-started/quickstart.md), whose `ProjectGraph`
and `Schema` classes live in the `dev.drizzql.docs.examples` package in the
repository's `docs/examples` fixture:

```java
import dev.drizzql.docs.examples.ProjectGraph;
import dev.drizzql.docs.examples.Schema;
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectRepository extends DrizzqlRepository<ProjectGraph.Project> {
    public ProjectRepository(@Qualifier("projectsDb") Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}
```

Bind a user repository to `usersDb` in the same way. Providing these
`Drizzql` beans makes the starter's auto-configuration back off; configure
each dialect explicitly and use a `@Qualifier` or `@Primary` wherever a
`Drizzql` bean is injected. A `SpringManagedDrizzql` constructed this way
uses the default codecs and no query logger unless a logger is supplied.

Choose the matching manager for Spring transaction boundaries:

```java
@Transactional("projectsTxManager")
public void renameProject(ProjectGraph.Project project) {
    projects.update(project).execute();
}
```

`projectsDb.transaction(...)` also uses `projectsTxManager`. The equivalent
user operation should use `usersTxManager`. Separate local transaction managers
do not make writes to both databases atomic; that requires an appropriate
distributed transaction solution.

### Route at runtime

For a runtime switch, Spring's `AbstractRoutingDataSource` can choose between
target data sources. Configure the routing data source as the one used by
both `SpringManagedDrizzql` and its transaction manager. Select the routing
key before entering the transaction, keep it stable until completion, and
clear or restore the context in a `finally` block. Thread-local routing
contexts do not automatically propagate to asynchronous work.

Each `Drizzql` instance has a fixed dialect, including when dialect discovery
is used at startup. Route only among targets compatible with that dialect;
use separately configured instances for different dialects. Drizzql does not
automatically route tables, perform cross-database joins, or provide atomic
transactions across routed databases. Routing is a Spring application
configuration, not a built-in Drizzql switch.

## SQLite demo configuration

```yaml
spring:
  datasource:
    url: jdbc:sqlite:drizzql-demo-spring.sqlite
    hikari:
      connection-init-sql: PRAGMA foreign_keys = ON

drizzql:
  dialect: sqlite
```

Flyway remains a separate dependency and lifecycle component. The demo selects
`classpath:db/migration/sqlite` or the PostgreSQL migration directory.

## Customization hooks

Provide a `Drizzql` bean to disable the auto-configured one. Provide one
`QueryLogger` bean to enable logging; mark the intended bean `@Primary` when
there are several.

The starter does not expose a `CodecRegistry` bean/property. An application
needing custom codecs must supply its own `Drizzql` configuration and decide
explicitly how Spring transaction participation is preserved. See
[Codecs](../database-and-execution/codecs.md).

