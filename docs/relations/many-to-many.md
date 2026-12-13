---
layout: docs
title: Many-to-many
description: Batch project members through the project_members junction.
permalink: /relations/many-to-many/
status: supported
toc: true
---

## Define both junction keys

```java
public static final Relationship MEMBERS =
        Relationship.manyToMany(
                Schema.Projects.KEY,
                Schema.ProjectMembers.PROJECT_KEY,
                Schema.ProjectMembers.USER_KEY,
                Schema.Users.KEY);

public static final RepositoryRelation<Project, User> PROJECT_MEMBERS =
        RepositoryRelation.of(
                Project.class,
                MEMBERS,
                User.class)
                .orderBy(Schema.Users.ID.asc());
```

Both junction keys must belong to `project_members`, and their arities must
match the parent and target keys respectively. Drizzql does not infer the
junction from a collection property.

## Fetch members

```java
RelationResult<Project> graph = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .with(PROJECT_MEMBERS)
        .fetch();

Project project = graph.roots().getFirst();
List<User> members = graph.related(PROJECT_MEMBERS, project);
```

The child select starts from `users`, joins the junction, and groups returned
users by the junction's project key:

```sql
SELECT "users"."tenant_id", "users"."id", "users"."name",
       "project_members"."tenant_id" AS "__drizzql_owner_0",
       "project_members"."project_id" AS "__drizzql_owner_1"
FROM "users"
INNER JOIN "project_members"
  ON ("project_members"."tenant_id" = "users"."tenant_id"
  AND "project_members"."user_id" = "users"."id")
WHERE ("project_members"."tenant_id" = ?
   AND "project_members"."project_id" = ?)
ORDER BY "users"."id" ASC
```

Binds: `["acme", 7L]`

Result: `List<User>` assembled for project `("acme", 7)`.

The loader adds the owner key as an internal projection even when the target
`RepositoryRelation` projection omits it. Target objects remain ordinary
records or Beans; junction rows are not exposed as entity results.
