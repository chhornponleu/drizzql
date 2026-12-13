---
layout: docs
title: Define relationships
description: Describe typed relationship keys and repository graph edges.
permalink: /relations/define-relationships/
status: supported
toc: true
---

## Separate shape from loading

A `Relationship` describes keys and cardinality. It does not choose a target
record, projection, filter, ordering, or mapping.

The canonical tenant schema uses composite identities:

```java
// projects: tenant_id, id, name
// tasks:    tenant_id, id, project_id, assignee_id, title
// users:    tenant_id, id, name
// project_members: tenant_id, project_id, user_id

public static final Key PROJECT_KEY =
        Key.of(Schema.Tasks.TENANT_ID, Schema.Tasks.PROJECT_ID);

Relationship projectsToTasks =
        Relationship.oneToMany(
                Schema.Projects.KEY,
                Schema.Tasks.PROJECT_KEY);
```

Key order is significant. Both sides of an edge must have equal arity, and the
ordered values must describe the same identity.

## Define all three cardinalities

```java
Relationship projectTasks =
        Relationship.oneToMany(
                Schema.Projects.KEY,
                Schema.Tasks.PROJECT_KEY);

Relationship taskAssignee =
        Relationship.manyToOne(
                Schema.Tasks.ASSIGNEE_KEY,
                Schema.Users.KEY);

Relationship projectMembers =
        Relationship.manyToMany(
                Schema.Projects.KEY,
                Schema.ProjectMembers.PROJECT_KEY,
                Schema.ProjectMembers.USER_KEY,
                Schema.Users.KEY);
```

A many-to-many declaration names both keys on one junction table. Drizzql does
not infer foreign keys from naming or Java fields.

## Configure a repository descriptor

`RepositoryRelation<P, C>` is the typed descriptor used by repository graphs.
It owns the target mapping and child query:

```java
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
                .orderBy(Schema.Tasks.ID.asc());
```

The target class is convention-mapped. Use the
`RepositoryMapping<C>` overload for explicit property names or metadata. The
child projection must include every column expected by that target mapper.

## Query-object descriptors

The lower-level `Relation<P, C>` implements `RelationDescriptor<P, C>` for
record-shaped query graphs:

```java
Relation<Project, Task> projectTasks =
        Relation.of(
                () -> Schema.Projects.TASKS,
                () -> Select.from(Schema.Tasks.TABLE)
                        .select(
                                Schema.Tasks.TENANT_ID.as("tenantId"),
                                Schema.Tasks.ID.as("id"),
                                Schema.Tasks.PROJECT_ID.as("projectId"),
                                Schema.Tasks.ASSIGNEE_ID.as("assigneeId"),
                                Schema.Tasks.TITLE.as("title"))
                        .orderBy(Schema.Tasks.ID.asc()),
                Task.class);
```

The descriptor supplier is resolved before loading. This does not create lazy
entity loading: calling `fetch()` still executes the explicitly requested
graph eagerly.
