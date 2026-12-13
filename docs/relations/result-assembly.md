---
layout: docs
title: Result assembly
description: Assemble DTOs from immutable RelationResult lookups.
permalink: /relations/result-assembly/
status: supported
toc: true
---

## Fetch roots and related rows

`RelationResult<R>` contains the root list and loaded rows indexed by graph
edge. Access is typed by both parent and child:

```java
RelationResult<Project> result = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .with(ProjectRelations.TASKS)
        .with(ProjectRelations.MEMBERS)
        .fetch();

List<Project> roots = result.roots();
List<Task> tasks =
        result.related(ProjectRelations.TASKS, roots.getFirst());
Optional<User> assignee =
        result.one(ProjectRelations.ASSIGNEE, tasks.getFirst());
```

## Assemble a response value

```java
public record ProjectView(
        String tenantId,
        long id,
        String name,
        List<TaskView> tasks,
        List<User> members) {}

public record TaskView(
        long id,
        String title,
        User assignee) {}

List<ProjectView> views = result.roots().stream()
        .map(project -> new ProjectView(
                project.tenantId(),
                project.id(),
                project.name(),
                result.related(ProjectRelations.TASKS, project).stream()
                        .map(task -> new TaskView(
                                task.id(),
                                task.title(),
                                result.one(
                                        ProjectRelations.ASSIGNEE,
                                        task).orElse(null)))
                        .toList(),
                result.related(
                        ProjectRelations.MEMBERS,
                        project)))
        .toList();
```

Result: a graph-shaped `List<ProjectView>`.

## Assembly semantics

Empty to-many edges return immutable empty lists. A missing many-to-one target
returns `Optional.empty()`. The graph does not populate a relationship field,
modify a Bean, or create a proxy. Records and Beans remain disconnected entity
values; DTO assembly is application code.

Fetch is explicit and eager for the requested edges. There is no lazy loading,
identity map, persistence context, or dirty tracking. A relation descriptor
that was not fetched, or one that occurs ambiguously more than once in the
graph, throws when it is used. Keep edge handles returned by the lower-level
API when the same descriptor intentionally appears multiple times.
