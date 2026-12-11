# Database connections

## Standalone

Construct `Drizzql` from a JDBC `DataSource`:

```java
Drizzql db = new Drizzql(dataSource, Dialects.POSTGRESQL);
```

Each top-level `select`, `insert`, `update`, or `delete` borrows one connection
and releases it after statements, result sets, and mapping finish. SQL and
mapper failures are not converted into leaked resources.

## Transactions

Pass work through the explicit transaction handle:

```java
db.transaction(tx -> {
    tx.insert(taskInsert);
    tx.update(taskUpdate);
    return tx.select(taskSelect, Records.mapper(Task.class));
});
```

The callback has one owned connection. On success, Drizzql commits once. On any
failure, it rolls back and restores connection state before releasing the
connection. The handle is invalid after the callback ends.

Repository methods should accept the `Transaction` handle when they must share
the caller's unit of work rather than opening a new connection.

## Nested transactions

`Transaction.transaction(...)` creates a JDBC savepoint:

```java
db.transaction(outer -> {
    outer.insert(first);

    try {
        outer.transaction(inner -> {
            inner.insert(second);
            throw new IllegalStateException("retry this part");
        });
    } catch (IllegalStateException expected) {
        // The savepoint is rolled back; the outer transaction can continue.
    }

    return null;
});
```

If an unsupported savepoint is detected, the nested body is not run. If a
nested failure escapes the outer callback, the outer transaction rolls back.

## Custom acquisition

Applications that integrate with a connection manager can implement
`ConnectionManager` and pass it to `Drizzql`. Implementations must return a
connection and release that same acquisition boundary exactly once.

## Spring Boot

Add `drizzql-spring-boot-starter`. For one eligible `DataSource`, the starter:

- creates a Spring-managed `Drizzql` bean;
- discovers the dialect from JDBC metadata when none is configured;
- acquires and releases connections through `DataSourceUtils`;
- participates in `PlatformTransactionManager` transactions.

Override dialect or DataSource selection:

```yaml
drizzql:
  dialect: postgresql
  data-source: primaryDataSource
```

Supported explicit dialect values are PostgreSQL, MySQL 8.4, and SQLite.
Provide your own `Drizzql` bean to back off from auto-configuration.

Calls made inside `@Transactional` reuse Spring's enclosing transaction:

```java
@Transactional
public long createTask(CreateTask command) {
    return db.transaction(tx -> tx.insertGeneratedKey(
            commandInsert(command),
            Tasks.ID));
}
```

Do not expect a multi-statement relation graph to be a stable snapshot unless
the caller supplies a transaction with the required isolation level.

Next: [relations](relations.md) or [query data](query-data.md).
