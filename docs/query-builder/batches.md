---
layout: docs
title: Batches
description: Execute ordered insert and update query-object batches over JDBC.
permalink: /query-builder/batches/
status: supported
toc: true
---

## Insert batch

Pass `Insert` objects rather than entities:

```java
int[] counts = db.insertBatch(
        Insert.into(Schema.Tasks.TABLE)
                .set(Schema.Tasks.TENANT_ID, "acme")
                .set(Schema.Tasks.PROJECT_ID, 41L)
                .set(Schema.Tasks.TITLE, "One"),
        Insert.into(Schema.Tasks.TABLE)
                .set(Schema.Tasks.TENANT_ID, "acme")
                .set(Schema.Tasks.PROJECT_ID, 41L)
                .set(Schema.Tasks.TITLE, "Two"));
```

Both rows render the same SQL:

```sql
INSERT INTO "tasks" ("tenant_id", "project_id", "title") VALUES (?, ?, ?)
```

Bind set 1: `["acme", 41L, "One"]`  
Bind set 2: `["acme", 41L, "Two"]`

Result: `[1, 1]`

## Update batch

```java
int[] counts = db.updateBatch(
        Update.table(Schema.Tasks.TABLE)
                .set(Schema.Tasks.TITLE, "One revised")
                .where(Schema.Tasks.TENANT_ID.eq("acme")
                        .and(Schema.Tasks.ID.eq(12L))),
        Update.table(Schema.Tasks.TABLE)
                .set(Schema.Tasks.TITLE, "Two revised")
                .where(Schema.Tasks.TENANT_ID.eq("acme")
                        .and(Schema.Tasks.ID.eq(13L))));
```

Result order is input order. Consecutive entries with identical SQL, bind
count, Java bind types, and SQL bind types share one JDBC prepared statement.
A shape change starts another group without reordering the result.

## Restrictions

Batch inserts cannot request returned rows or generated keys. Batch updates
cannot request returned rows. The query-object API does not define a delete
batch.

An empty top-level `Drizzql` batch returns an empty `int[]`. Repository
`insertBatch` and `updateBatch` require at least one entity.

JDBC batching is a transport optimization, not an implicit transaction. For
all-or-nothing behavior:

```java
db.transaction(tx -> {
    int[] first = tx.insertBatch(insertQueries);
    int[] second = tx.updateBatch(updateQueries);
    return new int[][] { first, second };
});
```
