---
layout: docs
title: Nested read
description: Load a parent list and batched child relations, then assemble a nested Java response with RelationResult.
permalink: /guides/nested-read/
status: supported
toc: true
---

Drizzql relation loading separates SQL rows from the nested Java response. It
loads one level at a time in batches instead of issuing one child query per
parent.

## Define the relationship

The Spring demo's todo table owns a one-to-many relationship:

```java
public static final Relationship NOTES =
        Relationship.oneToMany(Todos.KEY, TodoNotes.TODO_KEY);
```

Describe how child rows are projected and ordered:

```java
RepositoryRelation<TodoRow, TodoNote> NOTES =
        RepositoryRelation.of(
                        TodoRow.class,
                        Todos.NOTES,
                        TodoNote.class)
                .select(
                        TodoNotes.ID,
                        TodoNotes.TODO_ID,
                        TodoNotes.BODY)
                .orderBy(TodoNotes.ID.asc());
```

Select every column needed to construct `TodoNote`; repository relation children
use the same record/JavaBean repository mapping rules as root entities.

## Fetch and assemble

```java
private List<Todo> load(RepositorySelect<TodoRow> query) {
    RelationResult<TodoRow> result =
            query.with(TodoRelations.NOTES).fetch();

    return result.roots().stream()
            .map(todo -> new Todo(
                    todo.id(),
                    todo.title(),
                    todo.completed(),
                    result.related(TodoRelations.NOTES, todo)))
            .toList();
}
```

`RelationResult.related(...)` returns an unmodifiable snapshot list associated
by the extracted relationship key and relation descriptor. A different Java
object with the same key resolves the same related rows. `one(...)` is intended
for a many-to-one edge and enforces that no more than one target row exists for
a source key.

## Query count

For one relation:

- one statement loads the root page;
- one batched statement loads children when roots exist; and
- the SQLite bind limit can split a large child lookup into more statements.

The loader skips child work when roots are empty or all relevant source keys
are null.

For fifty todo roots, the demo test observes two selects and one child `IN (...)`
with fifty values. For 1,000 roots on SQLite, it observes three selects:
999 child binds plus one remaining bind.

Nested relations add their own batched level. They are not flattened into one
join and are not lazily fetched later.

## Limits and consistency

Per-relationship pagination is rejected; page roots instead. Child `where(...)`
and `orderBy(...)` filters are supported and apply to every batch.

Root and child statements are not a stable snapshot in standalone mode. In a
Spring application, put the whole fetch in `@Transactional(readOnly = true)`.
In plain Java, use `db.transaction(...)` and a repository scoped with
`.using(tx)` if transaction participation is required.

