---
layout: docs
title: CLI
description: Run SchemaKitCli generation and drift checks with a SchemaProvider, JDBC URL, dialect, and optional output file.
permalink: /migrations/cli/
status: supported
toc: true
---

The CLI entry point is `dev.drizzql.kit.SchemaKitCli`. Put the provider
class, `drizzql-kit` and `drizzql-core`, the provider's dependencies, and the
JDBC driver on the classpath.

## Generate

```bash
java -cp 'app.jar:dependencies/*' \
  dev.drizzql.kit.SchemaKitCli generate \
  --provider com.example.schema.ApplicationSchema \
  --url jdbc:postgresql://localhost:5432/drizzql_previous \
  --dialect postgresql \
  --user drizzql \
  --password secret \
  --output V3__projects.sql
```

Required options are:

- `--provider` — a class implementing `SchemaProvider`;
- `--url` — JDBC URL; and
- `--dialect`.

Optional options are `--user`, `--password`, and `--output`. Each option is a
`--name value` pair. The current parser does not support boolean flags, `--help`,
`--name=value`, or positional extra arguments.

If `--output` is omitted, generated SQL is written to standard output.

## Check

```bash
java -cp 'app.jar:dependencies/*' \
  dev.drizzql.kit.SchemaKitCli check \
  --provider com.example.schema.ApplicationSchema \
  --url jdbc:postgresql://localhost:5432/drizzql_live \
  --dialect postgresql \
  --user drizzql \
  --password secret
```

A clean check writes `Schema matches.` to standard output or the selected output
file. Drift writes each item to standard error and throws, making the process
fail.

## Accepted dialect names

| Name | Values accepted by the CLI |
| --- | --- |
| PostgreSQL | `postgresql`, `postgres` |
| MySQL 8.4 | `mysql`, `mysql8.4` |
| SQLite | `sqlite` |

These are intentionally the CLI's implemented values, not every alias accepted
by Spring `DialectDiscovery`.

## Provider loading and refusal policy

The provider class must implement `SchemaProvider` and have an accessible
no-argument constructor. The CLI creates one provider instance and calls
`schema()`.

For generation, any review item causes the CLI to print all review messages and
exit with `IllegalStateException`. It does **not** write the generated portion.

Protect command history and CI logs when passing `--password`. The CLI accepts
no password-file or environment-specific secret option in the current API.

