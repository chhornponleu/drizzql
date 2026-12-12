---
layout: default
title: Get started
permalink: /usage/get-started/
---

# Get started

## Requirements

- Java 21
- A JDBC driver for PostgreSQL, MySQL, or SQLite
- A `DataSource`

Add the core artifact:

```xml
<dependency>
  <groupId>dev.drizzql</groupId>
  <artifactId>drizzql-core</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Declare the schema

Schema classes describe physical database structure and retain typed column
references:

```java
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;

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

`generatedBigintColumn(...)` records an identity-generated value and
`primaryKey(...)` records its ordered key. Both are used by repository inserts
and entity updates.

## Define an entity and repository

Records and JavaBeans are supported. A record is the concise default:

```java
record Task(long id, String title) {
}

final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Tasks.TABLE);
    }
}
```

The repository binds one entity type to one table. Column names match entity
properties after removing underscores and comparing case-insensitively:
`created_at` matches `createdAt`.

## Execute ordinary CRUD

```java
Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
TaskRepository tasks = new TaskRepository(db);

Task created = tasks.insert(new Task(0, "First release")).returning();

Optional<Task> found = tasks.findByKey(created.id());

int changed = tasks.update()
        .set(Tasks.TITLE, "Release candidate")
        .where(Tasks.ID.eq(created.id()))
        .execute();

List<Task> page = tasks.select()
        .where(Tasks.TITLE.like("release%"))
        .orderBy(Tasks.ID.asc())
        .limit(20)
        .list();

int deleted = tasks.delete()
        .where(Tasks.ID.eq(created.id()))
        .execute();
```

Standalone operations borrow and release one connection. Use an explicit
transaction for multiple operations:

```java
Task created = db.transaction(tx ->
        tasks.using(tx)
                .insert(new Task(0, "Atomic task"))
                .returning());
```

## Dialect-specific insert results

PostgreSQL and SQLite support returned rows:

```java
Task created = tasks.insert(new Task(0, "Task")).returning();
```

MySQL 8.4 uses its separate generated-key operation:

```java
long id = tasks.insert(new Task(0, "Task")).generatedKey();
```

Unsupported returning requests fail before JDBC writes. No repository method
silently performs a follow-up select.

## Advanced SQL

Repositories are the default for entity CRUD. Use immutable query objects when
a statement is not naturally owned by one entity, must be rendered, or uses an
advanced projection:

```java
Select query = Select.from(Tasks.TABLE)
        .select(Tasks.ID, Tasks.TITLE)
        .where(Tasks.TITLE.like("release%"));

RenderedQuery rendered = query.render(Dialects.SQLITE);
List<Task> rows = db.select(query, Task.class);
```

Next: [repository](repository.md), [schema](schema.md), or
[relations](relations.md).
