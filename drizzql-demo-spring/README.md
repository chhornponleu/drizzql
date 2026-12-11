# Spring demo

The Spring demo uses the starter's Spring-managed `Drizzql` bean and the same
tenant/project/task domain as the standalone demo. By default it starts with a
persistent SQLite database, so it can be launched directly from an IDE:

```bash
../mvnw spring-boot:run
```

Flyway creates `drizzql-demo-spring.sqlite` and seeds two tenants with identical
local IDs. To use PostgreSQL instead, activate the `postgresql` profile:

```bash
export DRIZZQL_DATABASE_URL=jdbc:postgresql://localhost:5432/drizzql
export DRIZZQL_DATABASE_USER=drizzql
export DRIZZQL_DATABASE_PASSWORD=drizzql
../mvnw spring-boot:run -Dspring-boot.run.profiles=postgresql
```

Flyway applies and seeds two tenants with identical local IDs. Read either
tenant's graph:

```bash
curl http://localhost:8080/tenants/alpha/projects
curl http://localhost:8080/tenants/beta/projects
```

The nested read uses one root SELECT and one batched SELECT per requested
relationship inside the Spring transaction.

The demo also includes a tenant-free todo resource. Both `/todos` and `/todo`
are accepted:

```bash
curl http://localhost:8080/todos
curl -H 'Content-Type: application/json' \
  -d '{"title":"Write usage docs"}' \
  http://localhost:8080/todos
curl http://localhost:8080/todos/1
curl -X POST -H 'Content-Type: application/json' \
  -d '{"completed":true}' \
  http://localhost:8080/todos/1
curl -X DELETE http://localhost:8080/todos/1
```

`PUT /todos/{todoId}` is also available for updates.

## API documentation

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Scalar UI: `http://localhost:8080/scalar/` (or `/scalar/index.html`)
- Short redirect: `http://localhost:8080/docs`
