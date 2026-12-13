---
layout: docs
title: Keys and foreign keys
description: Declare ordered primary and relationship keys for tenant-safe repository and relation operations.
permalink: /schema/keys-and-foreign-keys/
status: supported
toc: true
---

A `Key` is an ordered, non-empty list of columns belonging to the same exact
table reference. Order matters for repository key lookups and relationship
batching.

## Primary keys

The canonical tenant schema declares:

```java
public static final Key KEY = TABLE.key;

// Projects and Users:
key = primaryKey(tenantId, id);

// Tasks:
key = primaryKey(tenantId, id);

// ProjectMembers:
key = primaryKey(tenantId, projectId, userId);
```

A project lookup therefore supplies tenant first and identifier second:

```java
Optional<ProjectGraph.Project> project =
        projects.findByKey("acme", 42L);
```

`findByKey(Object...)` checks the number and runtime types of the supplied
values. It is not a generic compile-time tuple, so tests should cover key
order.

Tenant isolation is part of the key shape, not an implicit repository rule.
Every query that targets tenant data must include the desired tenant condition.

## Relationship keys

Relationship keys do not have to be primary keys. They identify how rows match
across a cardinality:

```java
public static final Key PROJECT_KEY =
        Key.of(Schema.Tasks.TENANT_ID, Schema.Tasks.PROJECT_ID);

public static final Key ASSIGNEE_KEY =
        Key.of(Schema.Tasks.TENANT_ID, Schema.Tasks.ASSIGNEE_ID);
```

The canonical relationships use those ordered keys:

```java
public static final Relationship TASKS =
        Relationship.oneToMany(
                Schema.Projects.KEY,
                Schema.Tasks.PROJECT_KEY);

public static final Relationship ASSIGNEE =
        Relationship.manyToOne(
                Schema.Tasks.ASSIGNEE_KEY,
                Schema.Users.KEY);

public static final Relationship MEMBERS =
        Relationship.manyToMany(
                Schema.Projects.KEY,
                Schema.ProjectMembers.PROJECT_KEY,
                Schema.ProjectMembers.USER_KEY,
                Schema.Users.KEY);
```

Both key sides must contain compatible positions. A nullable source key such
as `ASSIGNEE_KEY` means a task may load no related user.

## Foreign-key metadata

`ForeignKey` is separate from a relationship. It records source and target
keys and requires equal arity:

```java
ForeignKey taskProject = new ForeignKey(
        Schema.Tasks.PROJECT_KEY,
        Schema.Projects.KEY);

ForeignKey taskAssignee = new ForeignKey(
        Schema.Tasks.ASSIGNEE_KEY,
        Schema.Users.KEY);

ForeignKey memberProject = new ForeignKey(
        Schema.ProjectMembers.PROJECT_KEY,
        Schema.Projects.KEY);

ForeignKey memberUser = new ForeignKey(
        Schema.ProjectMembers.USER_KEY,
        Schema.Users.KEY);
```

The record currently validates key arity and non-null references. It does not
infer delete/update actions or enforce a database constraint while rendering a
query.

Put `ForeignKey` values into a `drizzql-kit` `SchemaDefinition` when the
schema tool should compare or generate foreign-key structure. Core query and
repository execution does not consult them.

## Database enforcement

A `Key` and `ForeignKey` declaration describe Java metadata; the database must
still contain the matching primary key and foreign key. Keep table creation,
cascade/restrict behavior, and indexes in versioned DDL. A database that does
not enforce foreign keys can accept an inconsistent tenant or parent
identifier even when the Java key metadata is present.

Next: [Generated and default values](generated-and-default-values.md).

