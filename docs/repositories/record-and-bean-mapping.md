---
layout: docs
title: Record and Bean mapping
description: Map table columns to Java records or mutable JavaBeans.
permalink: /repositories/record-and-bean-mapping/
status: supported
toc: true
---

## Conventional names and types

Repository mapping removes underscores and compares property names without
case. It also accepts matching primitive and boxed Java types.

```java
public record Task(
        String tenantId,
        long id,
        long projectId,
        Long assigneeId,
        String title) {}
```

This maps `tenant_id`, `id`, `project_id`, `assignee_id`, and `title` to the
record components above. `long` matches a `Column<Long>`, while nullable
database values should use the boxed type.

A selected row is constructed as a fresh value:

```java
Task task = tasks.findByKey("acme", 12L).orElseThrow();
```

Result: `Task[tenantId=acme, id=12, projectId=7, assigneeId=3, title=Write docs]`

SQL `NULL` cannot be written into a primitive component. Use `Long`,
`Integer`, or another boxed type whenever the schema column is nullable.

## JavaBean mapping

A Bean must expose a no-argument constructor, a readable property, and a
setter for every mapped, loaded value.

```java
public final class MutableTask {
    private String tenantId;
    private Long id;
    private long projectId;
    private Long assigneeId;
    private String title;

    public MutableTask() {}

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public Long getAssigneeId() { return assigneeId; }
    public void setAssigneeId(Long assigneeId) { this.assigneeId = assigneeId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
}
```

The repository returns a new Bean instance populated through those setters:

```java
MutableTask loaded = mutableTasks.findByKey("acme", 12L).orElseThrow();
```

## Override a convention

`RepositoryMapping` is immutable. Each call returns the next mapping state.

```java
public record TaskDto(
        String tenantId,
        long id,
        long projectId,
        Long assigneeId,
        String headline) {}

public final class TaskDtoRepository
        extends DrizzqlRepository<TaskDto> {
    public TaskDtoRepository(Drizzql db) {
        super(db, RepositoryMapping.of(
                        TaskDto.class,
                        Schema.Tasks.TABLE)
                .primaryKey(Schema.Tasks.KEY)
                .generated(Schema.Tasks.ID)
                .column("headline", Schema.Tasks.TITLE));
    }
}
```

Assuming `TaskDto` has a `headline` property, the rendered insert uses the
database column `title`, while the mapped Java property remains `headline`.

Use `.ignore("displayLabel")` only for an extra entity property that is not a
table column. A table column cannot be ignored. Missing matches, duplicate
mappings, ambiguous normalized names, and incompatible Java types fail at
repository construction.
