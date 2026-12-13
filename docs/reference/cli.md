---
layout: docs
title: CLI
description: Command reference for SchemaKitCli generation and read-only schema drift checks.
permalink: /reference/cli/
status: limited
toc: true
---

## Support boundary

- **Supported:** `generate` and `check` commands, JDBC URL options, provider loading, review-item safety, and output to stdout or a file.
- **Limited:** generation is intentionally conservative and reviews selected structural database changes only.
- **Unsupported:** applying generated SQL, managing migration history, checksums, data backfills, or database creation.

## Entry point

The CLI is the Java class:

```text
dev.drizzql.kit.SchemaKitCli
```

Run it with the application/provider class, Drizzql core and Kit classes, and
the matching JDBC driver on the classpath. The Kit artifact does not provide
a separately installed command wrapper or shaded executable JAR.

```bash
java -cp "$DRIZZQL_CLASSPATH" dev.drizzql.kit.SchemaKitCli \
  generate \
  --provider com.example.ApplicationSchema \
  --url jdbc:postgresql://localhost:5432/drizzql_previous \
  --dialect postgresql \
  --user drizzql \
  --password secret \
  --output V2__reviewed_change.sql
```

Arguments use `--name value` pairs. They do not use `--name=value`.

## Commands

### `generate`

```text
SchemaKitCli generate \
  --provider CLASS \
  --url JDBC_URL \
  --dialect postgresql|mysql|sqlite \
  [--user USER] \
  [--password PASSWORD] \
  [--output FILE]
```

Generation:

1. creates a `SchemaKit` with the provider's `SchemaDefinition`;
2. reads the selected database's JDBC metadata;
3. builds a `MigrationPlan`;
4. writes `plan.sql()` only when `reviewItems()` is empty.

Without `--output`, accepted SQL is printed to standard output. With
`--output`, it is written directly to that path.

If any review item exists, the CLI prints each as:

```text
REVIEW [KIND] object: message
```

It then throws `IllegalStateException` and writes no SQL. A safe plan with no
statements produces an empty output string.

### `check`

```text
SchemaKitCli check \
  --provider CLASS \
  --url JDBC_URL \
  --dialect postgresql|mysql|sqlite \
  [--user USER] \
  [--password PASSWORD] \
  [--output FILE]
```

Checking is read-only. If no drift is found, the CLI writes:

```text
Schema matches.
```

to standard output or the selected output file.

If drift is found, each item is printed as:

```text
DRIFT [STRUCTURAL|UNSUPPORTED_OBJECT] object: message
```

The command then throws `IllegalStateException`.

## Required provider

`--provider` names a class implementing `SchemaProvider`:

```java
public final class ApplicationSchema implements SchemaProvider {
    @Override
    public SchemaDefinition schema() {
        return SchemaDefinition.builder()
                .table(Tasks.TABLE)
                .index("tasks_title_idx", Tasks.TABLE, false, Tasks.TITLE)
                .build();
    }
}
```

The provider must expose a no-argument constructor. `SchemaKitCli` loads and
invokes it through reflection, including accessible private constructors where
the runtime permits it.

## Dialect option

The CLI parser accepts these exact families:

| Profile | Accepted command values |
|---|---|
| PostgreSQL | `postgresql`, `postgres` |
| MySQL 8.4 | `mysql`, `mysql8.4` |
| SQLite | `sqlite` |

Values are lowercased by the parser. This is a smaller accepted set than the
Spring `DialectDiscovery` aliases.

## Review-item categories

| Kind | Meaning |
|---|---|
| `DESTRUCTIVE` | Adding a non-null column, changing keys, or removing a live item needs an explicit migration |
| `AMBIGUOUS_RENAME` | One expected-missing and one live-extra column resemble a rename |
| `TYPE_CHANGE` | Type/nullability change needs an explicit migration |
| `TABLE_REBUILD` | SQLite requires a reviewed rebuild for the structural change |
| `UNSUPPORTED_OBJECT` | The live managed table has an unmanaged object that Kit does not model |

The generator can currently emit create-table statements, nullable-column
additions, and index creation. It does not emit reviewed renames, drops, type
changes, key changes, data backfills, or table rebuilds.

Generated create-table statements do not emit identity/auto-increment or
database-default clauses from `Table`'s generated/default markers. Review and
complete such DDL before committing it.

## Safe usage

Use generation against a disposable schema rebuilt from previously committed
migrations, not directly against production as a migration guess. After review:

1. commit the SQL as a versioned migration;
2. apply it through Flyway or the deployment's migration runner;
3. test data survival and generated/default behavior;
4. regenerate and require an empty plan;
5. run `check` against the intended schema.

The CLI never runs a statement from the plan.
