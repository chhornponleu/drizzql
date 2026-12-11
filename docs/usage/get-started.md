---
layout: default
title: Get started
permalink: /usage/get-started/
---

# Get started

## Requirements

- Java 21
- A Maven build
- A JDBC driver for PostgreSQL, MySQL, or SQLite

Add the core artifact:

```xml
<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-core</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Add the driver for the engine you run. Drizzql does not install a JDBC driver
or open a connection for you.

## Declare a table

A table owns its columns. Publish static references for the declaration style
used throughout an application:

```java
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;

public final class Tasks extends Table {
    public static final Tasks TASKS = new Tasks();
    public static final ComparableColumn<Long> ID = TASKS.id;
    public static final StringColumn TITLE = TASKS.title;
    public static final Key PRIMARY_KEY = Key.of(ID);

    private final ComparableColumn<Long> id;
    private final StringColumn title;

    private Tasks() {
        super("tasks");
        id = bigintColumn("id", false);
        title = varcharColumn("title", false);
    }
}
```

The Java type, SQL storage type, owning table reference, and nullability are
kept on each column. This is why numeric columns do not expose string-only
operations such as `like`.

## Render SQL

```java
import dev.drizzql.query.RenderedQuery;
import dev.drizzql.query.Select;
import dev.drizzql.sql.Dialects;

RenderedQuery query = Select.from(Tasks.TASKS)
        .select(Tasks.ID, Tasks.TITLE)
        .where(Tasks.TITLE.like("release%"))
        .orderBy(Tasks.ID.asc())
        .limit(20)
        .render(Dialects.SQLITE);

String sql = query.sql();
List<?> values = query.binds().stream()
        .map(bind -> bind.value())
        .toList();
```

Rendering does not execute anything. It produces SQL and ordered bind
descriptors. The descriptors retain Java and SQL types, including for SQL
`NULL`.

## Execute a query

Create a `Drizzql` instance with a `DataSource` and one dialect:

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;

record Task(long id, String title) {}

Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);

List<Task> tasks = db.select(
        Select.from(Tasks.TASKS)
                .select(Tasks.ID, Tasks.TITLE)
                .where(Tasks.TITLE.like("release%")),
        Task.class);
```

Standalone operations borrow and release one connection. A transaction callback
owns one connection until the callback completes:

```java
Task task = db.transaction(tx -> {
    return tx.insertReturning(
                    Insert.into(Tasks.TASKS)
                            .set(Tasks.TITLE, "First release")
                            .returning(Tasks.ID, Tasks.TITLE),
                    Task.class)
            .getFirst();
});
```

The `Class<T>` overload is the concise record-mapping form. Drizzql still
discovers and maps record components internally; Java needs `Task.class` to
know the result type at runtime. A custom `RowMapper` remains available for
non-record or specialized mappings.

`RETURNING` is supported for PostgreSQL and SQLite. MySQL 8.4 continues to use
the separate generated-key operation:

```java
long id = tx.insertGeneratedKey(
        Insert.into(Tasks.TASKS)
                .set(Tasks.TITLE, "First release")
                .generatedKey(Tasks.ID),
        Tasks.ID);
```

Next: [schema](schema.md), [query data](query-data.md), or
[database connections](database-connections.md).
