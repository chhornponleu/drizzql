---
layout: default
title: Repository
permalink: /usage/repository/
---

# Repository

Repositories are the default Drizzql API for ordinary entity CRUD. They map
records or JavaBeans to one schema table and build the existing typed immutable
SQL queries.

## Define a repository

```java
@Repository
public class TodoRepository extends DrizzqlRepository<Todo> {
    public TodoRepository(Drizzql db) {
        super(db, Todos.TABLE);
    }
}
```

The superclass needs the entity type and an original table. The entity type is
inferred from the direct `DrizzqlRepository<T>` declaration. `@Repository` is
optional outside Spring.

When using Spring's repository exception-translation proxy, keep the concrete
repository class non-final so Spring can subclass it.

The table must expose its primary key. Generated/default metadata comes from
the schema. Conventional entity mapping matches column names to properties
after removing underscores and comparing case-insensitively:

```java
record Todo(Long id, String title, boolean completed, Instant createdAt) {
}
```

This maps `id`, `title`, `completed`, and `created_at` to `createdAt`.
Primitive and boxed types are matched, so `long` maps a `Long` column.

JavaBeans require a no-argument constructor, readable getters, and setters for
loaded values:

```java
public final class TodoBean {
    private Long id;
    private String title;
    private boolean completed;

    public TodoBean() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }
}
```

Use explicit mapping for renamed or view-only properties:

```java
super(db, RepositoryMapping.of(Todo.class, Todos.TABLE)
        .primaryKey(Todos.PRIMARY_KEY)
        .generated(Todos.ID)
        .defaulted(Todos.CREATED_AT)
        .column("displayName", Todos.TITLE)
        .ignore("notes"));
```

Missing, ambiguous, or type-incompatible matches fail when the repository is
constructed. The normal `super(db, table)` form uses schema metadata and
requires no explicit mapping.

## Insert

```java
Todo created = todos.insert(
        new Todo(null, "Write docs", false, null))
        .returning();

int inserted = todos.insert(
        new Todo(null, "Count only", false, null))
        .execute();
```

Generated columns are omitted. Null values for database-default columns are
also omitted. A non-null defaulted value is inserted explicitly.

`.generatedKey()` is the separate MySQL 8.4 path:

```java
long id = todos.insert(
        new Todo(null, "MySQL task", false, null))
        .generatedKey();
```

Generated values are never copied back into the input object. `returning()`
constructs and returns a fresh entity.

### Multi-row insert and batch

```java
List<Todo> created = todos.insertAll(List.of(
        new Todo(null, "One", false, null),
        new Todo(null, "Two", false, null)))
        .returning();

int[] counts = todos.insertBatch(incoming).execute();
```

`insertAll` creates one multi-value SQL statement and requires identical
included columns. `insertBatch` preserves one ordered JDBC batch count per
entity and permits different generated/default omission shapes. Neither batch
method is automatically a transaction.

### Conflict/upsert

PostgreSQL and SQLite:

```java
Todo saved = todos.insert(incoming)
        .includeGenerated(Todos.ID)
        .onConflictDoUpdate(
                ConflictUpdate.target(Todos.PRIMARY_KEY)
                        .set(Todos.TITLE, Todos.TITLE.excluded())
                        .set(Todos.COMPLETED, Todos.COMPLETED.excluded()))
        .returning();
```

`includeGenerated(column)` is explicit and requires a non-null entity value.
Use it only when the incoming entity intentionally owns the generated column.

Ignore a conflict:

```java
int changed = todos.insert(incoming)
        .includeGenerated(Todos.ID)
        .onConflictDoNothing(Todos.PRIMARY_KEY)
        .execute();
```

MySQL 8.4:

```java
int changed = todos.insert(incoming)
        .includeGenerated(Todos.ID)
        .onDuplicateKeyUpdate(
                ConflictUpdate.any()
                        .set(Todos.TITLE, Todos.TITLE.excluded()))
        .execute();
```

The conflict form is chosen explicitly. Drizzql validates dialect support
before executing.

## Select

```java
List<Todo> page = todos.select()
        .where(Todos.COMPLETED.eq(false))
        .orderBy(Todos.ID.asc())
        .limit(50)
        .offset(0)
        .list();

Optional<Todo> first = todos.select()
        .where(Todos.ID.eq(id))
        .first();

Optional<Todo> byKey = todos.findByKey(id);
```

`findByKey(...)` verifies the primary-key value count, Java types, and ordered
composite-key layout at runtime. Typed column conditions remain preferable for
more complex criteria.

Add projections or joins and map a different record:

```java
record TodoSummary(long id, String title) {
}

List<TodoSummary> summaries = todos.select()
        .select(Todos.ID, Todos.TITLE)
        .where(Todos.COMPLETED.eq(false))
        .list(TodoSummary.class);
```

Calling `.list()` without a projection maps the complete repository entity.
Calling `.list(Dto.class)` requires an explicit projection whose labels match
the DTO record.

## Update

Full-entity update derives `WHERE` from the primary key:

```java
int changed = todos.update(existing).execute();
Todo saved = todos.update(existing).returning();
```

Every mapped, non-key, non-generated column is assigned. Repositories do not
track dirty fields.

Use a partial typed update to assign only selected columns:

```java
int changed = todos.update()
        .set(Todos.COMPLETED, true)
        .where(Todos.ID.eq(id))
        .execute();
```

Returned updates are available on PostgreSQL and SQLite:

```java
List<Todo> rows = todos.update()
        .set(Todos.COMPLETED, true)
        .where(Todos.ID.in(ids))
        .returning();
```

Full-entity updates can be batched:

```java
int[] counts = todos.updateBatch(changedTodos).execute();
```

Every criteria update requires an explicit `where(...)`.

## Delete

```java
int deleted = todos.delete(existing).execute();

int deleted = todos.delete()
        .where(Todos.ID.eq(id))
        .execute();
```

Returned deletes follow dialect support:

```java
List<Todo> deleted = todos.delete()
        .where(Todos.COMPLETED.eq(true))
        .returning();
```

Entity delete derives a complete primary-key condition. Criteria delete without
`where(...)` is rejected.

## Transactions

Standalone:

```java
Todo created = db.transaction(tx -> {
    var todoStore = todos.using(tx);
    var noteStore = notes.using(tx);

    Todo todo = todoStore.insert(newTodo).returning();
    noteStore.insert(newNote(todo.id())).execute();
    return todo;
});
```

The scoped repositories share the transaction's one connection. Their handles
must not escape the callback.

Spring:

```java
@Transactional
public Todo createWithNote(CreateTodo command) {
    Todo todo = todos.insert(command.toTodo()).returning();
    notes.insert(command.toNote(todo.id())).execute();
    return todo;
}
```

The repository's `Drizzql` bean participates in the same Spring transaction as
`JdbcTemplate`. Repository methods do not start hidden transactions.

## Relations

```java
RelationResult<Todo> result = todos.select()
        .orderBy(Todos.ID.asc())
        .with(TodoRelations.NOTES)
        .fetch();

List<TodoNote> notes = result.related(TodoRelations.NOTES, result.roots().getFirst());
```

Relations load in batches and return explicit `RelationResult` graphs rather
than mutating entities or performing lazy loads. See [relations](relations.md).

## Terminals

| Operation | Terminal | Result |
|---|---|---|
| Insert one | `.execute()` | affected-row count |
| Insert one | `.returning()` | `T` on supported dialects |
| Insert one | `.generatedKey()` | generated-key type |
| Insert many | `.returning()` | `List<T>` on supported dialects |
| JDBC batch | `.execute()` | ordered `int[]` |
| Update/delete | `.execute()` | affected-row count |
| Update/delete | `.returning()` | `List<T>` on supported dialects |
| Select | `.list()` / `.first()` | `List<T>` / `Optional<T>` |
| Relation select | `.fetch()` | `RelationResult<T>` |

## Migrate from table-first execution

| Old form | Repository form | Advanced query form |
|---|---|---|
| `db.select(table)...list(Row.class)` | `repository.select()...list()` | `db.select(Select.from(table), mapper)` |
| `db.insert(table)...execute()` | `repository.insert(entity).execute()` | `db.insert(Insert.into(table))` |
| `db.insert(table)...returning(...)` | `repository.insert(entity).returning()` | `db.insertReturning(Insert...)` |
| `db.update(table)...where(...)` | `repository.update()...where(...).execute()` | `db.update(Update.table(table))` |
| `db.delete(table).where(...)` | `repository.delete().where(...).execute()` | `db.delete(Delete.from(table))` |

The table-first wrapper classes are not part of the current core API. Keep
business validation in services and database query composition in focused
repositories.

Next: [relations](relations.md) or [query data](query-data.md).
