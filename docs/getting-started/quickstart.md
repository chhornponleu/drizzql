---
layout: docs
title: Quick start
description: Insert and select tenant-scoped records using the canonical project and task schema.
permalink: /getting-started/quickstart/
status: supported
toc: true
---

This example uses the canonical `projects`, `users`, `tasks`, and
`project_members` declarations from [Tables and columns](../schema/tables-and-columns.md).
Create those tables with your migration runner before executing the Java
program; Drizzql does not run DDL.

## Define the entities and repositories

These records match the canonical column names after underscores are removed
and case is ignored:

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;

final class ProjectGraph {
    public record Project(String tenantId, long id, String name) {
    }

    public record Task(
            String tenantId,
            long id,
            long projectId,
            Long assigneeId,
            String title) {
    }

    public record User(String tenantId, long id, String name) {
    }

    private ProjectGraph() {
    }
}

final class ProjectRepository
        extends DrizzqlRepository<ProjectGraph.Project> {
    ProjectRepository(Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}

final class ProjectTaskRepository
        extends DrizzqlRepository<ProjectGraph.Task> {
    ProjectTaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}
```

The `0` task identifier is a placeholder. `Schema.Tasks.ID` is marked
generated, so repository inserts omit it unless the application explicitly
uses `.includeGenerated(...)`.

## Write a tenant-scoped workflow

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import java.util.List;
import org.sqlite.SQLiteDataSource;

public final class Quickstart {
    public static void main(String[] args) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:drizzql-demo-spring.sqlite");

        Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
        ProjectRepository projects = new ProjectRepository(db);
        ProjectTaskRepository tasks = new ProjectTaskRepository(db);

        projects.insert(new ProjectGraph.Project(
                        "acme", 42L, "Documentation"))
                .execute();

        ProjectGraph.Task created = tasks.insert(new ProjectGraph.Task(
                        "acme", 0, 42L, null, "Publish the guide"))
                .returning();

        List<ProjectGraph.Task> page = tasks.select()
                .where(Schema.Tasks.TENANT_ID.eq("acme"))
                .andWhere(Schema.Tasks.PROJECT_ID.eq(42L))
                .orderBy(Schema.Tasks.ID.asc())
                .limit(20)
                .list();

        System.out.println(created.id());
        System.out.println(page);
    }

    private Quickstart() {
    }
}
```

SQLite and PostgreSQL support `.returning()`. MySQL 8.4 users must use a
separate generated-key result:

```java
long taskId = tasks.insert(new ProjectGraph.Task(
                "acme", 0, 42L, null, "Publish the guide"))
        .generatedKey();
```

Generated-key retrieval is valid for one inserted row. It does not silently
perform a follow-up select.

## SQL produced for the page query

On SQLite or PostgreSQL, the select renders as:

```sql
SELECT "tasks"."tenant_id", "tasks"."id", "tasks"."project_id",
       "tasks"."assignee_id", "tasks"."title"
FROM "tasks"
WHERE ("tasks"."tenant_id" = ? AND "tasks"."project_id" = ?)
ORDER BY "tasks"."id" ASC
LIMIT ?
```

The bound values are `"acme"`, `42L`, and `20L`. MySQL uses the backtick quote
character but keeps the same bind positions.

The workflow deliberately includes `tenant_id` in every task condition. A
repository does not add tenant filtering automatically.

Next, read [Project structure](project-structure.md) or continue to the
[architecture concepts](../concepts/architecture.md).

