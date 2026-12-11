---
layout: default
title: Relations
permalink: /usage/relations/
---

# Relations

Declare typed relations alongside your schema, then request them with `with`.
Loading is batched, not one query per parent. See the runnable
[Spring demo schema](https://github.com/chhornponleu/drizzql/blob/main/drizzql-demo-spring/src/main/java/dev/drizzql/demo/spring/Schema.java)
and
[project service](https://github.com/chhornponleu/drizzql/blob/main/drizzql-demo-spring/src/main/java/dev/drizzql/demo/spring/ProjectService.java).
For a smaller tenant-free example, see
[todo service](https://github.com/chhornponleu/drizzql/blob/main/drizzql-demo-spring/src/main/java/dev/drizzql/demo/spring/TodoService.java):
it loads todo notes with `.with(Schema.Todos.NOTES)`.

## Declare relationships

Put each descriptor in its source table class. The type parameters are the
source and target record types:

```java
// Inside Projects
public static final Relation<Project, Task> TASKS = Relation.of(
        () -> Relationship.oneToMany(Projects.KEY, Tasks.PROJECT_KEY),
        Task.class);

public static final Relation<Project, User> MEMBERS = Relation.of(
        () -> Relationship.manyToMany(
                Projects.KEY, ProjectMembers.PROJECT_KEY,
                ProjectMembers.USER_KEY, Users.KEY),
        User.class);

// Inside Tasks
public static final Relation<Task, User> ASSIGNEE = Relation.of(
        () -> Relationship.manyToOne(Tasks.ASSIGNEE_KEY, Users.KEY),
        User.class);
```

Declare the ordered keys and junction keys explicitly: Drizzql cannot infer
which foreign key or junction to use. Composite key columns must match in
arity and order. The suppliers defer resolving the other schema classes,
avoiding eager static initialization cycles.

By default, the target projection is derived from the record's component
names. Column names match components ignoring case and underscores, so
`tenant_id` matches `tenantId`. Every component must have exactly one
matching column. The source record must also contain the relationship's key
components. For a different projection or ordered children, supply a query:

```java
public static final Relation<Project, Task> TASKS = Relation.of(
        () -> Relationship.oneToMany(Projects.KEY, Tasks.PROJECT_KEY),
        () -> Select.from(Tasks.TABLE)
                .select(taskColumns())
                .orderBy(Tasks.ID.asc()),
        Task.class);
```

The supplied query must target the relationship's target table; for
many-to-many it targets the final table, not the junction. It must project
every component needed by the target record, including keys needed for
nested relations.

## Build a graph

```java
RelationResult<Project> result = tx.query(
        Select.from(Projects.TABLE)
                .select(projectColumns())
                .where(Projects.TENANT_ID.eq(tenantId))
                .orderBy(Projects.ID.asc())
                .limit(50),
        Project.class)
        .with(Projects.TASKS, tasks -> tasks.with(Tasks.ASSIGNEE))
        .with(Projects.MEMBERS)
        .fetch();
```

Use `db.query(...)` outside a transaction or `tx.query(...)` inside one.
For an unfiltered query, `db.query(Projects.TABLE, Project.class)` derives
the root record projection by the same naming rules. For paging, use an
explicit `Select` with deterministic ordering and a unique tie-breaker.

## Assemble DTOs

`fetch()` returns root records and typed related rows, not automatically
nested records. Assemble your desired immutable response without more SQL:

```java
List<ProjectView> graph = result.roots().stream()
        .map(project -> new ProjectView(
                project.tenantId(),
                project.id(),
                project.name(),
                result.related(Projects.TASKS, project).stream()
                        .map(task -> new TaskView(
                                task.id(),
                                task.title(),
                                result.one(Tasks.ASSIGNEE, task).orElse(null)))
                        .toList(),
                result.related(Projects.MEMBERS, project)))
        .toList();
```

Empty to-many relations return immutable empty lists; missing nullable to-one
relations return `Optional.empty()`. Asking for a descriptor not present in
the graph, or one used more than once in the graph, fails explicitly. Use
distinct descriptors or the edge-handle API for repeated paths.

## Custom mapping and low-level loading

The existing edge API supports custom key functions and per-query
projections. For example:

```java
RelationQuery<Project> projects = new RelationLoader(tx).query(projectQuery, Project.class);
RelationEdge<Project, Task> tasks = projects.with(
        Relationship.oneToMany(Projects.KEY, Tasks.PROJECT_KEY),
        project -> RowKey.of(project.tenantId(), project.id()),
        taskQuery,
        Task.class);
RelationResult<Project> result = projects.fetch();
List<Task> rows = result.related(tasks, result.roots().getFirst());
```

`RelationLoader.load(...)` is also available for already-loaded parent rows,
custom mappers, and explicit `RelationOptions` bind budgets.

## Statement contract

The loader deduplicates full keys, accounts for fixed filter binds, and splits
them by the dialect's bind limit. A many-to-many batch joins the junction to
the target in one statement. Single-column lookup keys use `IN (?, ...)`;
composite keys use grouped equality conditions so each full key stays together.
Declared child ordering is preserved. Per-parent
child pagination is not supported; page roots instead.

| Graph | SELECT executions |
|---|---:|
| Empty root page with requested graph | 1 |
| Projects → tasks → assignee, one batch per edge | 3 |
| Same graph plus members | 4 |
| 11 project keys, 10-key task batch capacity | 3 |

Use `tx.query` to run the graph on the transaction's connection. A stable
snapshot across statements requires an appropriate isolation level for the
database and workload.

Next: [database connections](database-connections.md).
