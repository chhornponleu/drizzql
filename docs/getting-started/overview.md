---
layout: docs
title: Overview
description: Learn how Drizzql connects typed schema declarations, SQL builders, repositories, and JDBC execution.
permalink: /getting-started/overview/
status: supported
toc: true
---

Drizzql is a Java 21 library for declaring database tables in Java, building
typed SQL, and executing it through JDBC. It keeps entities and generated SQL
separate: a Java record describes application data, a `Table` describes the
database shape, and a repository connects the two.

Drizzql is not an ORM. It has no persistent sessions, dirty checking, lazy
proxies, or identity map. Every query is explicit, every write is visible, and
every database boundary remains JDBC.

## The three pieces

1. **Schema declarations** describe physical tables, columns, keys, and JDBC
   value types.
2. **Query builders or repositories** form a `Select`, `Insert`, `Update`, or
   `Delete`.
3. **A `Drizzql` executor** renders that query for a dialect, binds typed
   values, and runs it through a `DataSource`.

The same table declarations are used throughout the application:

```java
import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.repository.DrizzqlRepository;

record Project(String tenantId, long id, String name) {
}

final class ProjectRepository extends DrizzqlRepository<Project> {
    ProjectRepository(Drizzql db) {
        super(db, Schema.Projects.TABLE);
    }
}
```

This repository is a concrete class, not an interface or generated proxy. Its
generic entity type must directly extend `DrizzqlRepository`, unless an
explicit `RepositoryMapping` is supplied.

## A first query

With the [canonical schema](../schema/tables-and-columns.md), select projects
belonging to one tenant:

```java
ProjectRepository projects = new ProjectRepository(db);

List<Project> acmeProjects = projects.select()
        .where(Schema.Projects.TENANT_ID.eq("acme"))
        .orderBy(Schema.Projects.ID.asc())
        .limit(50)
        .list();
```

The values `"acme"` and `50` become JDBC binds rather than SQL text. The
columns, entity property names, and key order are checked before execution.

## Choose the level of abstraction

Use a repository for ordinary entity CRUD, mapping, generated keys, and
explicit relationship loading. Use immutable query objects for reusable
statements, custom record projections, diagnostics, or statements that are not
owned by one entity.

```java
Select query = Select.from(Schema.Tasks.TABLE)
        .select(Schema.Tasks.ID, Schema.Tasks.TITLE)
        .where(Schema.Tasks.TENANT_ID.eq("acme"));

RenderedQuery rendered = query.render(Dialects.SQLITE);
List<TaskSummary> rows = db.select(query, TaskSummary.class);
```

Here `TaskSummary` must have components named `id` and `title`, or the
projection must provide matching aliases.

## What Drizzql does not own

Drizzql does not create a `DataSource`, apply migrations, infer columns from a
live database, or manage database-wide transactions for you. It also does not
track an entity after a query returns. Use a migration tool for physical DDL
and an explicit transaction or Spring transaction for a unit of work.

## Support at a glance

{% include components/feature-matrix.html %}

Start with [Why Drizzql?](why-drizzql.md), then follow the
[installation](installation.md) and [quick-start](quickstart.md) pages.

