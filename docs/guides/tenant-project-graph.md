---
layout: docs
title: Tenant project graph
description: Model and load a tenant-scoped project graph with composite keys, nested task assignees, and many-to-many members.
permalink: /guides/tenant-project-graph/
status: supported
toc: true
---

This guide follows the Spring demo's project graph. It keeps the tenant in every
relationship key so equal project or user IDs from different tenants cannot be
joined together.

## Define composite keys

The parent and child share `tenant_id`:

```java
public static final class Projects extends Table {
    public static final Projects TABLE = new Projects();
    public static final StringColumn TENANT_ID = TABLE.tenantId;
    public static final ComparableColumn<Long> ID = TABLE.id;
    public static final StringColumn NAME = TABLE.name;
    public static final Key KEY = TABLE.key;

    private final StringColumn tenantId;
    private final ComparableColumn<Long> id;
    private final StringColumn name;
    private final Key key;

    private Projects() {
        super("projects");
        tenantId = varcharColumn("tenant_id", false);
        id = bigintColumn("id", false);
        name = varcharColumn("name", false);
        key = primaryKey(tenantId, id);
    }
}
```

The task table declares an equivalent key using its own columns:

```java
public static final Key PROJECT_KEY =
        Key.of(TENANT_ID, PROJECT_ID);
```

For the project-to-task edge, define the relationship with matching arity:

```java
Relationship tasks =
        Relationship.oneToMany(
                Schema.Projects.KEY,
                Schema.Tasks.PROJECT_KEY);
```

Do not use project ID alone. The root extractor and child lookup must both
produce two-component `RowKey` values in the same order.

## Describe repository edges

```java
RepositoryRelation<ProjectGraph.Project, ProjectGraph.Task> TASKS =
        RepositoryRelation.of(
                        ProjectGraph.Project.class,
                        Schema.Projects.TASKS,
                        ProjectGraph.Task.class)
                .select(
                        Schema.Tasks.TENANT_ID,
                        Schema.Tasks.ID,
                        Schema.Tasks.PROJECT_ID,
                        Schema.Tasks.ASSIGNEE_ID,
                        Schema.Tasks.TITLE)
                .orderBy(Schema.Tasks.ID.asc())
                .with(ASSIGNEE);

RepositoryRelation<ProjectGraph.Project, ProjectGraph.User> MEMBERS =
        RepositoryRelation.of(
                ProjectGraph.Project.class,
                Schema.Projects.MEMBERS,
                ProjectGraph.User.class);
```

`ASSIGNEE` is a many-to-one edge from the task's `(tenant_id, assignee_id)` key
to the user key. `Projects.MEMBERS` is a many-to-many relationship whose
junction table also contains both `tenant_id` and project/user IDs.

All edge projections must include the fields required to construct the child
record. The relationship loader adds its own internal target/owner columns when
they are absent from the projection.

## Page and fetch roots

```java
@Transactional(readOnly = true)
public List<ProjectGraph.ProjectView> readProjects(String tenantId) {
    RelationResult<ProjectGraph.Project> result = projects.select()
            .where(Schema.Projects.TENANT_ID.eq(tenantId))
            .orderBy(Schema.Projects.ID.asc())
            .with(ProjectRelations.TASKS)
            .with(ProjectRelations.MEMBERS)
            .fetch();

    return result.roots().stream()
            .map(project -> new ProjectGraph.ProjectView(
                    project.tenantId(),
                    project.id(),
                    project.name(),
                    result.related(ProjectRelations.TASKS, project).stream()
                            .map(task -> new ProjectGraph.TaskView(
                                    task.id(),
                                    task.title(),
                                    result.one(
                                            ProjectRelations.ASSIGNEE,
                                            task).orElse(null)))
                            .toList(),
                    result.related(ProjectRelations.MEMBERS, project)))
            .toList();
}
```

The root query must apply the tenant filter; Drizzql relations do not infer or
inject tenant policy. Child queries are constrained by root keys, but a missing
root filter still reads every permitted tenant from the root table.

## Bounded statement behavior

For one fetched level, the loader performs one root select, then at most the
number of child batches required by the dialect bind budget. One-to-many,
many-to-one, and many-to-many levels are processed as explicit edges.

The compatibility TCK verifies two composite-key roots load their children in
one batched relationship select in addition to the root statement.

Use a Spring `@Transactional` boundary or a Drizzql transaction with scoped
repositories to share one connection. A consistent cross-statement snapshot
also depends on the database and configured isolation level; Drizzql does not
change isolation by itself. Otherwise the standalone operations use separate
JDBC transaction boundaries.

