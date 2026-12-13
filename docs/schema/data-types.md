---
layout: docs
title: Data types
description: Map the Table column helpers to Java types, SQL types, and dialect-specific JDBC codecs.
permalink: /schema/data-types/
status: supported
toc: true
---

The public `Table` helpers create typed `Column<T>` objects. The helper fixes
the Java type and `SqlType`, while the boolean argument declares nullability
for normal, non-generated, non-defaulted columns.

## Column helpers

| Helper | Java type | Column class | `SqlType` |
|---|---|---|---|
| `booleanColumn(name, nullable)` | `Boolean` | `Column<Boolean>` | `BOOLEAN` |
| `smallintColumn(name, nullable)` | `Short` | `ComparableColumn<Short>` | `SMALLINT` |
| `integerColumn(name, nullable)` | `Integer` | `ComparableColumn<Integer>` | `INTEGER` |
| `bigintColumn(name, nullable)` | `Long` | `ComparableColumn<Long>` | `BIGINT` |
| `generatedBigintColumn(name)` | `Long` | `ComparableColumn<Long>` | `BIGINT` |
| `varcharColumn(name, nullable)` | `String` | `StringColumn` | `VARCHAR` |
| `timestampColumn(name, nullable)` | `Instant` | `Column<Instant>` | `TIMESTAMP` |
| `defaultedTimestampColumn(name)` | `Instant` | `Column<Instant>` | `TIMESTAMP` |
| `uuidColumn(name, nullable)` | `UUID` | `Column<UUID>` | `UUID` |
| `enumColumn(name, Type.class, nullable)` | Enum `Type` | `Column<Type>` | `VARCHAR` |
| `jsonbColumn(name, nullable)` | `String` | `Column<String>` | `JSONB` |

The generated and defaulted timestamp helpers mark metadata and are always
declared non-null in Java. For a normal timestamp that may be `NULL`, pass
`true` to `timestampColumn`.

## Type-specific example

```java
import dev.drizzql.schema.Column;
import dev.drizzql.schema.ComparableColumn;
import dev.drizzql.schema.Key;
import dev.drizzql.schema.Table;
import java.time.Instant;
import java.util.UUID;

public final class AuditEvents extends Table {
    public enum Kind {
        CREATED,
        UPDATED
    }

    public static final AuditEvents TABLE = new AuditEvents();
    public static final ComparableColumn<Long> ID = TABLE.id;
    public static final Column<UUID> CORRELATION_ID = TABLE.correlationId;
    public static final Column<Kind> KIND = TABLE.kind;
    public static final Column<Instant> RECORDED_AT = TABLE.recordedAt;
    public static final Column<String> DETAILS = TABLE.details;

    private final ComparableColumn<Long> id;
    private final Column<UUID> correlationId;
    private final Column<Kind> kind;
    private final Column<Instant> recordedAt;
    private final Column<String> details;

    private AuditEvents() {
        super("audit_events");
        id = generatedBigintColumn("id");
        correlationId = uuidColumn("correlation_id", false);
        kind = enumColumn("kind", Kind.class, false);
        recordedAt = defaultedTimestampColumn("recorded_at");
        details = jsonbColumn("details", false);
        primaryKey(id);
    }
}
```

`AuditEvents` is an illustrative non-tenant extension. `details` requires
PostgreSQL because the JSONB codec is registered only for that dialect.

## Dialect storage

| Value | PostgreSQL | MySQL 8.4 | SQLite |
|---|---|---|---|
| `UUID` | JDBC native UUID | 36-character text | text |
| `Instant` | UTC offset/timestamp | JDBC timestamp | epoch milliseconds |
| `JSONB` | PostgreSQL `JSONB` value as `String` | No codec | No codec |
| Enum | The enum name in `VARCHAR` | The enum name in `VARCHAR` | The enum name in `VARCHAR` |

`jsonbColumn(...)` does not parse, validate, or transform JSON. Its Java value
is a `String`; the PostgreSQL codec binds it as a JDBC `OTHER` value.

## Current type limits

`SqlType` contains metadata names such as `DECIMAL`, `REAL`, `DOUBLE`, `TEXT`,
`BINARY`, `DATE`, and `TIME`, but `Table` currently exposes no matching public
column helper for those types. Do not assume a helper exists or cast a column
to force such storage. A standard application table can only use the helpers
listed above.

In particular, there is no public `decimalColumn(...)` helper. A migration's
precision and scale are not inferred from a Java entity.

Next: [Keys and foreign keys](keys-and-foreign-keys.md).

