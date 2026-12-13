---
layout: docs
title: Define a repository
description: Define a concrete, table-bound repository for ordinary entity CRUD.
permalink: /repositories/define-a-repository/
status: supported
toc: true
---

## Start with an entity and table

Repositories are concrete classes that extend `DrizzqlRepository<T>`. The
entity must map every column on one original table.

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;

public record Project(String tenantId, long id, String name) {}

public final class ProjectRepository
        extends DrizzqlRepository<Project> {
    public ProjectRepository(Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}
```

The examples in this section use the tenant-scoped tables `projects`,
`tasks`, `users`, and `project_members`. Their identity keys begin with
`tenant_id`.

## Construction rules

`DrizzqlRepository<T>` reads the entity type from the direct, concrete generic
declaration. This works:

```java
final class TaskRepository extends DrizzqlRepository<Task> {
    TaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}
```

This does not provide Drizzql with a concrete entity:

```java
interface TaskRepository {}
```

Interface repositories, dynamic repository proxies, and inherited unresolved
generic types are not supported. Keep the repository as a concrete Java class.
If a framework subclasses it for interception, the class must be
non-final.

`super(db, table)` automatically uses the table's primary key and
generated/default metadata. The table must be the original declaration, not an
alias.

## Find by the table key

```java
Optional<Project> project =
        projects.findByKey("acme", 41L);
```

For the PostgreSQL or SQLite renderer:

```sql
SELECT "projects"."tenant_id", "projects"."id", "projects"."name"
FROM "projects"
WHERE ("projects"."tenant_id" = ? AND "projects"."id" = ?)
LIMIT ?
```

Binds: `["acme", 41L, 1L]`

Result: `Optional[Project[tenantId=acme, id=41, name=...] ]`

Key values are positional in the exact order declared by the table's `Key`.
Use the explicit typed `select()` conditions when a criterion is not a full
primary key.

## Configure behavior explicitly

Pass `RepositoryMapping<T>` to the other constructor when conventions or
schema metadata are insufficient:

```java
public record HeadlineTask(
        String tenantId,
        long id,
        long projectId,
        Long assigneeId,
        String headline) {}

public final class HeadlineTaskRepository
        extends DrizzqlRepository<HeadlineTask> {
    public HeadlineTaskRepository(Drizzql db) {
        super(db, RepositoryMapping.of(
                        HeadlineTask.class,
                        Schema.Tasks.TABLE)
                .primaryKey(Schema.Tasks.KEY)
                .generated(Schema.Tasks.ID)
                .column("headline", Schema.Tasks.TITLE));
    }
}
```

Mapping validation runs when the repository is constructed, before a query is
executed. Repository methods do not create schemas, infer relations, or start
transactions.
