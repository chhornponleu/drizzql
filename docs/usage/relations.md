---
layout: default
title: Relations
permalink: /usage/relations/
---

# Relations

Repositories load requested relationships in batches. Schema declares only
ordered key/cardinality metadata; repository relation declarations own target
mapping, projection, filtering, and ordering.

## Declare schema relationships

```java
// Inside Schema.Projects
public static final Relationship TASKS =
        Relationship.oneToMany(Projects.PRIMARY_KEY, Tasks.PROJECT_KEY);

public static final Relationship MEMBERS =
        Relationship.manyToMany(
                Projects.PRIMARY_KEY,
                ProjectMembers.PROJECT_KEY,
                ProjectMembers.USER_KEY,
                Users.PRIMARY_KEY);

// Inside Schema.Tasks
public static final Relationship ASSIGNEE =
        Relationship.manyToOne(Tasks.ASSIGNEE_KEY, Users.PRIMARY_KEY);
```

Key columns, composite arity, and order are explicit. Drizzql does not guess
which foreign key or junction to use.

## Configure repository relations

```java
public static final RepositoryRelation<Task, User> ASSIGNEE =
        RepositoryRelation.of(
                Task.class,
                Schema.Tasks.ASSIGNEE,
                User.class);

public static final RepositoryRelation<Project, Task> TASKS =
        RepositoryRelation.of(
                Project.class,
                Schema.Projects.TASKS,
                Task.class)
                .select(
                        Schema.Tasks.TENANT_ID,
                        Schema.Tasks.ID,
                        Schema.Tasks.PROJECT_ID,
                        Schema.Tasks.ASSIGNEE_ID,
                        Schema.Tasks.TITLE)
                .orderBy(Schema.Tasks.ID.asc())
                .with(ASSIGNEE);

public static final RepositoryRelation<Project, User> MEMBERS =
        RepositoryRelation.of(
                Project.class,
                Schema.Projects.MEMBERS,
                User.class);
```

The parent class is explicit so fluent generic inference remains stable. The
target class is convention-mapped to the relationship target table. Use an
explicit `RepositoryMapping<C>` overload for renamed target properties.

## Fetch a graph

```java
RelationResult<Project> result = projects.select()
        .where(Schema.Projects.TENANT_ID.eq(tenantId))
        .orderBy(Schema.Projects.ID.asc())
        .limit(50)
        .with(ProjectRelations.TASKS)
        .with(ProjectRelations.MEMBERS)
        .fetch();
```

The root select and every relation batch use one connection when invoked with
`projects.using(tx).select()`, or Spring's enclosing `@Transactional`.

## Assemble response models

`fetch()` returns root entities and typed related rows. It does not mutate
entities or introduce lazy loading:

```java
List<ProjectView> graph = result.roots().stream()
        .map(project -> new ProjectView(
                project.tenantId(),
                project.id(),
                project.name(),
                result.related(ProjectRelations.TASKS, project).stream()
                        .map(task -> new TaskView(
                                task.id(),
                                task.title(),
                                result.one(ProjectRelations.ASSIGNEE, task).orElse(null)))
                        .toList(),
                result.related(ProjectRelations.MEMBERS, project)))
        .toList();
```

Empty to-many relationships return immutable empty lists. Missing to-one
relationships return `Optional.empty()`.

## Transaction use

```java
RelationResult<Project> graph = db.transaction(tx ->
        projects.using(tx).select()
                .where(Schema.Projects.TENANT_ID.eq(tenantId))
                .orderBy(Schema.Projects.ID.asc())
                .with(ProjectRelations.TASKS)
                .with(ProjectRelations.MEMBERS)
                .fetch());
```

Supply the isolation level required for a stable snapshot. A transaction
shares a connection, but it does not change the database's isolation policy.

## Statement contract

The loader:

- deduplicates full lookup keys;
- reserves bind slots for fixed child filters;
- splits keys by the full key arity and dialect bind limit;
- joins the junction to the target for many-to-many batches;
- preserves child ordering;
- never falls back to per-parent N+1 queries.

| Graph | SELECT executions |
|---|---:|
| Empty root page with requested graph | 1 |
| Projects -> tasks -> assignee, one batch per edge | 3 |
| Same graph plus members | 4 |
| 11 project keys with 10-key task capacity | 3 |

Per-child pagination is intentionally unsupported. Page roots with deterministic
ordering and a unique tie-breaker instead.

The lower-level `RelationLoader` edge API remains available for custom key
functions, custom mappers, already-loaded roots, and explicit bind budgets.

Next: [database connections](database-connections.md) or
[repository](repository.md).
