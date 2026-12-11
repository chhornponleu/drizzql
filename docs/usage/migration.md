---
layout: default
title: Migration
permalink: /usage/migration/
---

# Migration

Drizzql's migration tooling lives in `drizzql-kit`. It generates reviewable
structural SQL and performs read-only drift checks. Flyway or another migration
runner remains responsible for applying committed files and tracking history.

## Define the managed schema

Build a `SchemaDefinition` from the same table references used by queries:

```java
SchemaDefinition schema = SchemaDefinition.builder()
        .table(Tasks.TASKS, Tasks.PRIMARY_KEY)
        .foreignKey(new ForeignKey(
                Tasks.PROJECT_KEY,
                Projects.PRIMARY_KEY))
        .index(
                "tasks_project_lookup",
                Tasks.TASKS,
                false,
                Tasks.PROJECT_ID)
        .build();
```

Applications that invoke the CLI can expose a no-argument `SchemaProvider`:

```java
public final class ApplicationSchema implements SchemaProvider {
    @Override
    public SchemaDefinition schema() {
        return schemaDefinition();
    }
}
```

## Generate a plan

```java
SchemaKit kit = new SchemaKit(dataSource, schema, Dialects.POSTGRESQL);
MigrationPlan plan = kit.generate();

for (ReviewItem item : plan.reviewItems()) {
    System.err.println(item);
}

String sql = plan.sql();
```

Generation reads JDBC metadata from a disposable, same-dialect database
rebuilt from the previously committed migrations. It does not mutate that
schema.

The initial generator emits:

- create-table statements;
- nullable-column additions;
- create-index statements.

Potential renames, column drops, narrowing conversions, key changes, and
SQLite table rebuilds are review items rather than guessed SQL. Resolve those
with an explicit migration. An unchanged schema produces an empty plan.

## Check drift

```java
List<SchemaDrift> drift = kit.check();
```

Drift checking is read-only and limited to the managed schema. It reports:

- structural differences such as missing columns, types, keys, or indexes;
- unsupported or unmanaged database objects separately.

It does not validate Flyway migration history or checksums.

## CLI entry point

`SchemaKitCli` supports generation and checking when the provider and JDBC
driver are on the classpath:

```text
dev.drizzql.kit.SchemaKitCli generate \
  --provider com.example.ApplicationSchema \
  --url jdbc:postgresql://localhost:5432/drizzql_previous \
  --dialect postgresql \
  --user drizzql \
  --password secret \
  --output V3__change.sql

dev.drizzql.kit.SchemaKitCli check \
  --provider com.example.ApplicationSchema \
  --url jdbc:postgresql://localhost:5432/drizzql_live \
  --dialect postgresql \
  --user drizzql \
  --password secret
```

The CLI refuses to write generated SQL when the plan contains review items.
Inspect and resolve those items first.

## Apply reviewed SQL

Commit accepted SQL as a versioned Flyway migration, then apply it in the
normal deployment pipeline. The demos keep migrations under
`src/main/resources/db/migration`.

For an upgrade, use this sequence:

1. Reconstruct the previous schema from committed migrations.
2. Generate and review the new SQL.
3. Seed or restore representative data into a test database.
4. Apply the migration and verify data survival.
5. Run the generator again and require an empty diff.
6. Run the read-only drift check against the live schema.

MySQL DDL can commit implicitly. If MySQL application is interrupted, inspect
the live schema before retrying, repair or baseline the partially applied
objects with a reviewed recovery migration, and keep Flyway history consistent
with the actual database.

Next: [get started](get-started.md).
