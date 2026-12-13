---
layout: docs
title: Dialect capabilities
description: Exact quoting, pagination, returning, generated-key, conflict, bind, and value-conversion profiles for built-in dialects.
permalink: /reference/dialect-capabilities/
status: supported
toc: true
---

## Support boundary

- **Supported:** the exact pinned PostgreSQL 17.12, MySQL 8.4.13, and SQLite JDBC profiles in the compatibility matrix.
- **Limited:** custom `Dialect` implementations must fit the renderer's capability record and are not automatically compatibility-tested.
- **Unsupported:** Oracle, SQL Server, MariaDB as a separately guaranteed target, and dynamic engine-version feature negotiation.

## Core capability matrix

| Capability | PostgreSQL | MySQL 8.4 | SQLite |
|---|---|---|---|
| Dialect object | `Dialects.POSTGRESQL` | `Dialects.MYSQL_84` | `Dialects.SQLITE` |
| Identifier quote | `"` | `` ` `` | `"` |
| Pagination SQL | `LIMIT ? OFFSET ?` | `LIMIT ? OFFSET ?` | `LIMIT ? OFFSET ?` |
| Returned rows | Supported | Unsupported | Supported |
| Returned-column maximum | Unlimited by profile | 0 | Unlimited by profile |
| JDBC generated key | Supported | Supported | Supported |
| Bind budget used by relation loader | 32,767 | 65,535 | 999 |
| Conflict syntax | `ON CONFLICT` | `ON DUPLICATE KEY UPDATE` | `ON CONFLICT` |
| Conflict update target required | Yes | Target is not selectable | No |

The renderer checks these capabilities before execution. For example, a
MySQL `returning(...)` statement throws
`UnsupportedDialectFeatureException` before a mutation is sent to JDBC.

## Returned rows and generated keys

PostgreSQL and SQLite:

```java
List<Task> created = db.insertReturning(query, Task.class);
List<Task> updated = db.updateReturning(query, Task.class);
List<Task> deleted = db.deleteReturning(query, Task.class);
```

MySQL 8.4 uses a separate single-row generated-key path for inserted identity
values:

```java
long id = db.insertGeneratedKey(
        Insert.into(Tasks.TABLE)
                .set(Tasks.TITLE, "new")
                .generatedKey(Tasks.ID),
        Tasks.ID);
```

Generated-key retrieval cannot be combined with returned rows, conflict
updates, or multiple inserted rows.

## Conflict syntax

PostgreSQL requires an explicit target for `ON CONFLICT ... DO UPDATE`:

```java
Insert query = Insert.into(Tasks.TABLE)
        .set(Tasks.ID, id)
        .set(Tasks.TITLE, title)
        .onConflictDoUpdate(
                ConflictUpdate.target(Tasks.ID)
                        .set(Tasks.TITLE, Tasks.TITLE.excluded()));
```

SQLite permits targetless `ON CONFLICT DO UPDATE` according to its capability
record, and supports targetless `DO NOTHING` forms. Applications should still
name a target where the intended uniqueness rule matters.

MySQL requires:

```java
onDuplicateKeyUpdate(
        ConflictUpdate.any()
                .set(Tasks.TITLE, Tasks.TITLE.excluded()))
```

It rejects selection of a conflict target and a conflict-update `WHERE` clause.

## Value conversion

| Value | PostgreSQL | MySQL 8.4 | SQLite |
|---|---|---|---|
| UUID | Native JDBC `UUID` | String | String |
| `Instant` | UTC offset object | JDBC timestamp | Epoch milliseconds |
| Enum from `enumColumn` | String name | String name | String name |
| JSONB | String through `Types.OTHER` | Unsupported codec | Unsupported codec |

`Drizzql` does not switch SQL behavior from a driver version at runtime. The
selected `Dialect` controls rendering and codec decisions.

## Pinned targets

| Profile | Engine | JDBC driver |
|---|---|---|
| PostgreSQL | `postgres:17.12` | `org.postgresql:postgresql:42.7.5` |
| MySQL 8.4 | `mysql:8.4.13` | `com.mysql:mysql-connector-j:9.2.0` |
| SQLite | Engine embedded by Xerial | `org.xerial:sqlite-jdbc:3.49.1.0` |

Passing another engine through JDBC discovery does not extend this matrix.
MariaDB is recognized as the MySQL name by `DialectDiscovery`, but no separate
MariaDB compatibility suite is pinned.

## Custom dialects

`Dialect` is public and a custom implementation can provide identifier
quoting and a `DialectCapabilities` record. This is a limited extension:

- renderer capability fields must match the target's SQL;
- codec implementations may branch on `dialect.id()`;
- relation bind splitting trusts `bindLimit()`;
- only `ON_CONFLICT` and `ON_DUPLICATE_KEY` conflict styles exist;
- only `LIMIT_OFFSET` and `FETCH_FIRST` pagination styles exist.

A custom dialect is not supported merely because rendering succeeds once. Run
its CRUD, codec, transaction, relation, and failure tests against a pinned
engine and driver.

See [compatibility](compatibility.md) for the release test policy.
