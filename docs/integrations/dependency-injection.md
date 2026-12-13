---
layout: docs
title: Dependency injection
description: Inject Drizzql repositories and extension hooks into plain Java and Spring applications with clear ownership.
permalink: /integrations/dependency-injection/
status: supported
toc: true
---

Drizzql does not require a dependency-injection framework. It exposes
constructor-based dependencies so applications can wire one shared
`Drizzql` instance and focused repositories.

## Spring constructor injection

The starter creates a bean of type `Drizzql`. A repository subclass can receive
it through an ordinary constructor:

```java
@Repository
public final class ProjectRepository
        extends DrizzqlRepository<Project> {
    public ProjectRepository(Drizzql db) {
        super(db, Projects.TABLE);
    }
}
```

Inject that repository into services:

```java
@Service
public final class ProjectService {
    private final ProjectRepository projects;

    public ProjectService(ProjectRepository projects) {
        this.projects = projects;
    }
}
```

No Drizzql annotations, entity manager, session, or proxy are required on a
repository. Spring may still proxy the service for transaction interception.
For multiple databases, use qualified `Drizzql` instances as described in
[Multiple data sources](spring-boot.md#multiple-data-sources).

## Plain Java composition

The same graph is ordinary Java:

```java
Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
TaskRepository tasks = new TaskRepository(db);
TaskService service = new TaskService(tasks);
```

Register the `DataSource` as an application-owned resource. Construct codec and
logger instances before `Drizzql`; those settings are immutable dependencies
of the execution object.

## `QueryLogger` as a bean

```java
@Bean
QueryLogger queryLogger() {
    return QueryLogger.onCompletion(metrics ->
            logger.info("Drizzql operation took {} ns",
                    metrics.elapsedNanos()));
}
```

The auto-configuration uses one available `QueryLogger`. If several beans are
present, use `@Primary` so Spring can select one. A logger is called
synchronously, so its implementation and destination must be thread-safe.

## Replace the auto-configured database bean

```java
@Bean
Drizzql drizzql(DataSource dataSource) {
    CodecRegistry codecs =
            CodecRegistry.defaults().withCodec(new TaskStatusCodec());
    return new Drizzql(
            new DataSourceConnectionManager(dataSource),
            Dialects.SQLITE,
            codecs);
}
```

Because a user `Drizzql` bean exists, the starter backs off. This example owns
only the Drizzql connection lifecycle; it is not `SpringManagedDrizzql` and does
not automatically participate in `PlatformTransactionManager`.

If Spring-managed transactions are required, prefer the starter's default
registry and query logger. The starter currently has no public
`SpringManagedDrizzql` constructor accepting a custom `CodecRegistry`.

## Dependency boundaries

- Keep repositories focused on one entity/table mapping.
- Keep table and relation declarations stable and share them across modules.
- Do not inject a transaction handle outside the transaction callback.
- Do not inject or cache a borrowed JDBC `Connection`.
- Keep `DataSource`, pool, Flyway, and credentials owned by the application or
  framework, not by a repository.

