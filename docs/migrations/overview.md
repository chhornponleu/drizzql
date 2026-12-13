---
layout: docs
title: Migrations overview
description: Understand SchemaKit as a read-only schema diff and review tool used before an external migration runner.
permalink: /migrations/overview/
status: supported
toc: true
---

`drizzql-kit` inspects a JDBC database and compares the managed portion with a
Java `SchemaDefinition`. It generates reviewable SQL and reports drift; it does
not apply SQL, maintain a migration history, or replace Flyway/Liquibase.

## Responsibilities

| Component | Responsibility |
| --- | --- |
| Drizzql table classes and `SchemaDefinition` | Describe the Java schema that queries and the kit agree on |
| `SchemaKit.generate()` | Read an earlier schema and produce a `MigrationPlan` |
| Reviewer/application | Resolve review items and turn accepted statements into versioned migration files |
| Flyway or another runner | Apply committed migrations and record history |
| `SchemaKit.check()` | Read a live schema and report managed drift |

The kit opens and closes connections through the supplied `DataSource`. Generate
and check operations do not mutate database objects.

## Dependency

```xml
<dependency>
  <groupId>io.github.chhornponleu</groupId>
  <artifactId>drizzql-kit</artifactId>
  <version>0.1.1</version>
</dependency>
```

The kit depends on `drizzql-core`. It does not include Flyway or a database
driver.

## Recommended flow

1. Define or update the `Table` and `RepositoryMapping` declarations.
2. Build a `SchemaDefinition` through a `SchemaProvider`.
3. Recreate a disposable "previous" database from committed migrations.
4. Run generation and inspect every statement and review item.
5. Add an explicitly versioned Flyway migration.
6. Test the migration on representative data.
7. Apply it in the normal deployment path.
8. Run generation again and require an empty plan.
9. Run drift checking against the live schema.

Use a committed migration baseline for generation, not an unversioned
production database. This makes the diff reproducible and keeps generated SQL
out of the runtime mutation path.

## Start with a provider

```java
public final class ApplicationSchema implements SchemaProvider {
    @Override
    public SchemaDefinition schema() {
        return SchemaDefinition.builder()
                .table(Tasks.TABLE)
                .build();
    }
}
```

The provider must expose a no-argument constructor for the CLI. Java and CLI
callers otherwise use the same `SchemaKit`, `MigrationPlan`, and
`SchemaDrift` APIs.

