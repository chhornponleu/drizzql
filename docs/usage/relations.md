# Relations

Drizzql relation loading is explicit and batched. It does not discover ORM
mappings or execute a query for each root object.

## Declare relationships

Use the same ordered keys declared by the schema:

```java
Relationship projectTasks = Relationship.oneToMany(
        Projects.KEY,
        Tasks.PROJECT_KEY);

Relationship taskAssignee = Relationship.manyToOne(
        Tasks.ASSIGNEE_KEY,
        Users.KEY);

Relationship projectMembers = Relationship.manyToMany(
        Projects.KEY,
        ProjectMembers.PROJECT_KEY,
        ProjectMembers.USER_KEY,
        Users.KEY);
```

Composite keys must have matching arity and order. For many-to-many, the two
junction keys are joined to the target table in one batch query.

## Load roots first

Page roots with deterministic ordering and a unique tie-breaker:

```java
RelationLoader loader = new RelationLoader(tx);

List<Project> projects = loader.loadRoots(
        Select.from(Projects.TABLE)
                .select(projectColumns())
                .where(Projects.TENANT_ID.eq(tenantId))
                .orderBy(Projects.ID.asc())
                .limit(50),
        Records.mapper(Project.class));
```

## Load one relationship

Provide the root-to-key function, child query, and child mapper:

```java
RelatedRows<Project, Task> tasks = loader.load(
        projectTasks,
        projects,
        project -> RowKey.of(project.tenantId(), project.id()),
        Select.from(Tasks.TABLE)
                .select(taskColumns())
                .orderBy(Tasks.ID.asc()),
        Records.mapper(Task.class));
```

Drizzql:

1. removes duplicate full lookup keys;
2. ignores root keys containing `null`;
3. reserves binds for fixed filters;
4. divides keys across batches by full key arity and the dialect bind limit;
5. preserves declared child ordering;
6. groups every target row by the complete key.

Do not add per-parent limits to the child query. Page the roots; all children
of selected roots are returned.

## Assemble DTOs

`RelatedRows` provides immutable relationship access:

```java
List<TaskView> taskViews = tasks.children(project).stream()
        .map(task -> new TaskView(
                task.id(),
                task.title(),
                assignees.one(task).orElse(null)))
        .toList();

List<ProjectView> graph = tasks.assemble((project, projectTasks) ->
        new ProjectView(
                project.id(),
                project.name(),
                projectTasks,
                members.children(project)));
```

- Empty to-many relationships return immutable empty lists.
- A missing nullable to-one relationship is `Optional.empty()` through `one`.
- Multiple target rows for a many-to-one key are rejected.
- DTO construction is bottom-up: load leaves, then assemble parent views.

## Many-to-many

The child query targets the relation's final table. The loader adds the
junction join and selects the junction owner key:

```java
RelatedRows<Project, User> members = loader.load(
        projectMembers,
        projects,
        project -> RowKey.of(project.tenantId(), project.id()),
        Select.from(Users.TABLE)
                .select(userColumns())
                .orderBy(Users.ID.asc()),
        Records.mapper(User.class));
```

The junction join counts as one batch statement, not a separate owner lookup.

## Statement contract

The statement budget is one root `SELECT` plus one `SELECT` per nonempty batch
and requested relationship:

| Graph | Statements |
|---|---:|
| Empty root page with requested graph | 1 |
| Projects → tasks → assignee, one batch per edge | 3 |
| Same graph plus members | 4 |
| 11 project keys, 10-key task batch capacity | 3 |

Run relation loading through `tx` when every graph statement must share one
connection and snapshot.

Next: [database connections](database-connections.md).
