---
layout: docs
title: Rollback with JdbcTemplate
description: Roll back Drizzql and Spring JdbcTemplate writes through the same Spring DataSource transaction.
permalink: /guides/rollback-with-jdbctemplate/
status: supported
toc: true
---

The Spring starter uses `DataSourceUtils`, so Drizzql can participate in the
same `PlatformTransactionManager` transaction as `JdbcTemplate`.

## Use a transaction boundary around both calls

```java
@Transactional
public Task createTask(CreateTask command) {
    Task task = tasks.insert(command.toTask()).returning();
    jdbc.update(
            "INSERT INTO audit_log(task_id, message) VALUES (?, ?)",
            task.id(),
            "created");
    return task;
}
```

If either repository or `JdbcTemplate` call throws a runtime exception that
escapes, Spring marks the transaction for rollback.

Repository terminal operations use their normal Spring-bound `DataSource`.
Do not construct `Drizzql` or `JdbcTemplate` around different `DataSource`
instances for this case; they would not share the same resource.

## Explicit `db.transaction(...)`

When code owns the boundary directly, scope repositories with the
`Transaction`:

```java
assertThrows(IllegalStateException.class, () ->
        db.transaction(tx -> {
            tasks.using(tx)
                    .insert(new Task(
                            "acme", 0, 42L, null, "Drizzql"))
                    .execute();

            jdbc.update(
                    "INSERT INTO tasks(tenant_id, project_id, title) VALUES (?, ?, ?)",
                    "acme", 42L, "JdbcTemplate");

            throw new IllegalStateException("roll back both");
        }));
```

For a `SpringManagedDrizzql`, `transaction(...)` delegates to
`TransactionTemplate`. `JdbcTemplate` resolves the same transaction-bound
connection. The tests verify the second statement is not visible after the
exception.

## Join an enclosing Spring transaction

```java
transactionTemplate.executeWithoutResult(status -> {
    jdbc.update(
            "INSERT INTO tasks(tenant_id, project_id, title) VALUES (?, ?, ?)",
            "acme", 42L, "outer");

    db.transaction(tx -> {
        tasks.using(tx)
                .insert(new Task(
                        "acme", 0, 42L, null, "inner"))
                .execute();
        return null;
    });

    throw new IllegalStateException("outer rollback");
});
```

With default propagation, Drizzql participates in the outer transaction rather
than committing its inner callback. Throwing afterward rolls back both writes.

## Checked and caught exceptions

Runtime exceptions and errors propagate and trigger Spring's usual rollback
rules. A checked exception is handled according to the `@Transactional`
rollback-for policy. If application code catches a failure and returns
normally, the transaction can commit unless code explicitly marks it
rollback-only.

Do not use `DataSource.getConnection()` directly inside a transaction to bypass
Spring resource binding, and do not call manual `commit()` or `rollback()` on a
Drizzql-owned callback connection.

