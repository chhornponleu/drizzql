---
layout: docs
title: Project structure
description: Organize schema declarations, models, repositories, relations, services, and migrations in a Drizzql application.
permalink: /getting-started/project-structure/
status: supported
toc: true
---

Drizzql does not require a package layout or code generator. A small separation
between database references and application models keeps the dependencies easy
to inspect.

## Suggested layout

```text
src/main/java/com/example/tasks/
  schema/
    Schema.java
  model/
    ProjectGraph.java
  repository/
    ProjectRepository.java
    ProjectTaskRepository.java
    UserRepository.java
    ProjectMemberRepository.java
  relation/
    ProjectRelations.java
  service/
    ProjectService.java
src/main/resources/db/migration/
  V1__tenant_schema.sql
```

`Schema.java` contains the canonical `Projects`, `Users`, `Tasks`, and
`ProjectMembers` tables. `ProjectGraph.java` contains Java records:
`Project`, `Task`, `User`, and any service-facing views. Repository classes are
concrete and small; transaction and HTTP concerns belong in the service or
framework layer.

## Schema package

Expose stable table and column references:

```java
public final class Schema {
    public static final class Tasks extends Table {
        public static final Tasks TABLE = new Tasks();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> ASSIGNEE_ID =
                TABLE.assigneeId;
        public static final StringColumn TITLE = TABLE.title;
        public static final Key PROJECT_KEY =
                Key.of(TENANT_ID, PROJECT_ID);
        public static final Key ASSIGNEE_KEY =
                Key.of(TENANT_ID, ASSIGNEE_ID);
        public static final Key KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> assigneeId;
        private final StringColumn title;
        private final Key key;

        private Tasks() {
            super("tasks");
            tenantId = varcharColumn("tenant_id", false);
            id = generatedBigintColumn("id");
            projectId = bigintColumn("project_id", false);
            assigneeId = bigintColumn("assignee_id", true);
            title = varcharColumn("title", false);
            key = primaryKey(tenantId, id);
        }
    }

    private Schema() {
    }
}
```

This class uses the complete canonical task declaration; the full
[schema page](../schema/tables-and-columns.md) also declares projects, users,
and membership rows. Repositories require their table to have or map a primary
key.

Keep table declarations deterministic. Column declaration order also controls
the default repository insert, select, and returned-column order.

## Repository package

Use a separate concrete repository for each entity/table mapping:

```java
public final class ProjectTaskRepository
        extends DrizzqlRepository<ProjectGraph.Task> {
    public ProjectTaskRepository(Drizzql db) {
        super(db, Schema.Tasks.TABLE);
    }
}
```

If an entity property cannot be matched by normalized name, use an explicit
`RepositoryMapping`; do not rename the physical column only to satisfy
mapping. A JavaBean requires setters for mapped properties, while a record uses
its canonical constructor.

## Relation package

Keep graph-specific projections and ordering outside the physical table
declaration:

```java
public static final RepositoryRelation<
        ProjectGraph.Project, ProjectGraph.Task> TASKS =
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
                .orderBy(Schema.Tasks.ID.asc());
```

This separation lets multiple services select different child projections
without changing the canonical table.

## Migrations and modules

Put physical constraints, defaults, generated-ID strategy, indexes, and foreign
keys in versioned DDL under `resources/db/migration`. Flyway or another
migration runner owns application and history. `drizzql-kit` can compare a
`SchemaDefinition` and generate review items, but it is optional and never
executes schema changes.

In a multi-module project, keep the library boundaries visible:

- `drizzql-core` for application schema, queries, repositories, and execution;
- `drizzql-spring-boot-starter` only for Spring-managed integration;
- `drizzql-kit` for reviewed migration assistance and drift checks;
- application records and services outside the Drizzql modules.

Continue to [Architecture](../concepts/architecture.md) or study the complete
[canonical schema](../schema/tables-and-columns.md).

