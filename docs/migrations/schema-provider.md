---
layout: docs
title: Schema provider
description: Build a SchemaKit SchemaDefinition from Drizzql tables, keys, foreign keys, and indexes for API or CLI use.
permalink: /migrations/schema-provider/
status: supported
toc: true
---

A `SchemaDefinition` tells SchemaKit which tables and objects it manages. Build
it from the same `Table`, `Column`, `Key`, and `ForeignKey` references used by
the application.

## Define managed tables

```java
SchemaDefinition schema = SchemaDefinition.builder()
        .table(Projects.TABLE)
        .table(Tasks.TABLE)
        .foreignKey(new ForeignKey(
                Tasks.PROJECT_KEY,
                Projects.KEY))
        .index(
                "tasks_project_lookup",
                Tasks.TABLE,
                false,
                Tasks.PROJECT_ID)
        .build();
```

Register a table before adding its foreign keys or indexes. `table(...)` uses
the table's declared primary key; `table(table, key)` accepts an explicit key
from that same table. The builder rejects:

- duplicate table management;
- a primary key that belongs to another table;
- foreign keys or indexes for an unregistered table; and
- empty index names or index-column lists.

Only supported `Table` declarations are used here. The builder is not a new DDL
DSL and does not infer generated/default semantics, check constraints, triggers,
views, or application-specific SQL functions.

## Define expected indexes

```java
.index(
        "tasks_tenant_project_lookup",
        Tasks.TABLE,
        false,
        Tasks.TENANT_ID,
        Tasks.PROJECT_ID)
```

Index identity includes its name in the declaration, column order, and
uniqueness. Generation also detects a missing index whose live column sequence
and uniqueness match an expected definition.

## Expose a provider

```java
public final class ApplicationSchema implements SchemaProvider {
    @Override
    public SchemaDefinition schema() {
        return buildApplicationSchema();
    }
}
```

`SchemaProvider` contains one method, `schema()`. The CLI reflects a public or
accessible no-argument constructor. A provider with required constructor
arguments cannot be loaded by `SchemaKitCli`.

Keep schema creation deterministic. Do not inspect credentials, the network, or
the live database while constructing a `SchemaDefinition`.

## Use it in Java

```java
SchemaDefinition expected = new ApplicationSchema().schema();
SchemaKit kit = new SchemaKit(dataSource, expected, Dialects.POSTGRESQL);
```

`SchemaDefinition.tables()` returns an immutable copied list.
`table(name)` performs a case-normalized lookup and returns `null` when the table
is not managed.

