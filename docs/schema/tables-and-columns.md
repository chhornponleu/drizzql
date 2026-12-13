---
layout: docs
title: Tables and columns
description: Declare the canonical tenant project, user, task, and project-member schema with Drizzql table metadata.
permalink: /schema/tables-and-columns/
status: supported
toc: true
---

A table declaration is an ordinary Java class extending `Table`. It owns the
physical table name, column references, primary key, and optional relationship
metadata. Query objects and repositories use the exact column objects exposed
by that class.

## Canonical tenant schema

The Spring demo uses the following tenant-scoped tables:

```java
import dev.drizzql.relation.Relationship;
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.StringColumn;
import dev.drizzql.schema.Table;

public final class Schema {
    private Schema() {
    }

    public static final class Projects extends Table {
        public static final Projects TABLE = new Projects();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = TABLE.key;
        public static final Relationship TASKS =
                Relationship.oneToMany(KEY, Tasks.PROJECT_KEY);
        public static final Relationship MEMBERS =
                Relationship.manyToMany(
                        KEY,
                        ProjectMembers.PROJECT_KEY,
                        ProjectMembers.USER_KEY,
                        Users.KEY);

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

    public static final class Users extends Table {
        public static final Users TABLE = new Users();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final StringColumn NAME = TABLE.name;
        public static final Key KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> id;
        private final StringColumn name;
        private final Key key;

        private Users() {
            super("users");
            tenantId = varcharColumn("tenant_id", false);
            id = bigintColumn("id", false);
            name = varcharColumn("name", false);
            key = primaryKey(tenantId, id);
        }
    }

    public static final class Tasks extends Table {
        public static final Tasks TABLE = new Tasks();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> ID = TABLE.id;
        public static final ComparableColumn<Long> PROJECT_ID = TABLE.projectId;
        public static final ComparableColumn<Long> ASSIGNEE_ID = TABLE.assigneeId;
        public static final StringColumn TITLE = TABLE.title;
        public static final Key KEY = TABLE.key;
        public static final Key PROJECT_KEY =
                Key.of(TENANT_ID, PROJECT_ID);
        public static final Key ASSIGNEE_KEY =
                Key.of(TENANT_ID, ASSIGNEE_ID);
        public static final Relationship ASSIGNEE =
                Relationship.manyToOne(ASSIGNEE_KEY, Users.KEY);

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

    public static final class ProjectMembers extends Table {
        public static final ProjectMembers TABLE = new ProjectMembers();
        public static final StringColumn TENANT_ID = TABLE.tenantId;
        public static final ComparableColumn<Long> PROJECT_ID =
                TABLE.projectId;
        public static final ComparableColumn<Long> USER_ID = TABLE.userId;
        public static final Key PROJECT_KEY =
                Key.of(TENANT_ID, PROJECT_ID);
        public static final Key USER_KEY =
                Key.of(TENANT_ID, USER_ID);
        public static final Key KEY = TABLE.key;

        private final StringColumn tenantId;
        private final ComparableColumn<Long> projectId;
        private final ComparableColumn<Long> userId;
        private final Key key;

        private ProjectMembers() {
            super("project_members");
            tenantId = varcharColumn("tenant_id", false);
            projectId = bigintColumn("project_id", false);
            userId = bigintColumn("user_id", false);
            key = primaryKey(tenantId, projectId, userId);
        }
    }
}
```

`Column` is imported for less specialized types such as boolean, enum, UUID,
timestamp, and JSONB columns.

## Declaration rules

Each physical column is created once in the constructor. Expose the same object
through a `public static final` field so repositories and queries retain object
identity.

The final boolean on normal column helpers is nullability:

- `false` means a non-null column;
- `true` means a nullable column.

For example, `Schema.Tasks.ASSIGNEE_ID` is nullable, while project and task
identifiers are not. Null checks use `isNull()` or `isNotNull()` rather than
`eq(null)`.

`primaryKey(...)` records an ordered key and permits exactly one primary-key
declaration on a table. A repository requires that declaration unless an
explicit `RepositoryMapping` supplies another key.

## Physical schema boundary

Table metadata is used by the query and repository model. It does not create
the table, enable foreign keys, choose an index, or apply `DEFAULT` syntax.
Keep the matching physical DDL in versioned migrations.

Continue with [Data types](data-types.md), then
[Keys and foreign keys](keys-and-foreign-keys.md).

