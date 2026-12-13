---
layout: docs
title: Plain Java
description: Configure Drizzql, a JDBC DataSource, schema classes, and repositories in a Java 21 application without Spring.
permalink: /integrations/plain-java/
status: supported
toc: true
---

The core artifact has no framework or pool dependency. A plain Java application
provides a `DataSource`, chooses a dialect, and constructs `Drizzql`.

## Add core and a driver

```xml
<dependency>
  <groupId>io.github.chhornponleu</groupId>
  <artifactId>drizzql-core</artifactId>
  <version>0.1.1</version>
</dependency>
```

Add one tested JDBC driver at runtime:

- `org.postgresql:postgresql:42.7.5`;
- `com.mysql:mysql-connector-j:9.2.0`; or
- `org.xerial:sqlite-jdbc:3.49.1.0`.

See [Maven](maven.md) and [Gradle](gradle.md) for complete dependency
examples.

## Create a file-backed SQLite application

```java
SQLiteDataSource dataSource = new SQLiteDataSource();
dataSource.setUrl("jdbc:sqlite:tasks.sqlite");
dataSource.setEnforceForeignKeys(true);

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
TaskRepository tasks = new TaskRepository(db);
```

Apply migrations before normal repository work. The standalone demo uses
Flyway with versioned files under `db/migration`; Drizzql itself does not create
the physical database schema.

## Declare the mapped table

```java
public final class Tasks extends Table {
    public static final Tasks TABLE = new Tasks();
    public static final ComparableColumn<Long> ID = TABLE.id;
    public static final StringColumn TITLE = TABLE.title;
    public static final Key PRIMARY_KEY = TABLE.key;

    private final ComparableColumn<Long> id;
    private final StringColumn title;
    private final Key key;

    private Tasks() {
        super("tasks");
        id = generatedBigintColumn("id");
        title = varcharColumn("title", false);
        key = primaryKey(id);
    }
}
```

The declaration drives query typing and repository mapping. It is not a DDL
generator. The generated and default markers describe repository insert
behavior; the database migration must create the matching identity/default
behavior.

## Create a repository

```java
public record Task(long id, String title) {}

public final class TaskRepository extends DrizzqlRepository<Task> {
    public TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}
```

Use the repository for entity CRUD:

```java
Task created = tasks.insert(new Task(0, "Release")).returning();
Optional<Task> found = tasks.findByKey(created.id());

int changed = tasks.update()
        .set(Tasks.TITLE, "Release candidate")
        .where(Tasks.ID.eq(created.id()))
        .execute();
```

On MySQL, retrieve a generated identity with `generatedKey()` and then fetch
the row rather than requesting `returning()`.

## Own the `DataSource`

`Drizzql` does not close the `DataSource`. If the application creates a pool,
close that pool during shutdown. If it uses the driver's simple
`DataSource`, configure credentials, connection initialization, and lifecycle
at that boundary.

One `Drizzql` instance is built from a single `DataSource`, dialect, codec
registry, and logger. Reuse it and its repositories; operations borrow and
release connections rather than retaining a connection permanently.

## Explicit atomic work

```java
db.transaction(tx -> {
    tasks.using(tx)
            .insert(new Task(0, "Atomic"))
            .returning();
    return tasks.using(tx)
            .insert(new Task(0, "Also atomic"))
            .returning();
});
```

Use `.using(tx)` for every repository in the callback. See
[Transactions and savepoints](../database-and-execution/transactions-and-savepoints.md).

