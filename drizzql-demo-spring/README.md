# Spring demo

The Spring demo uses the starter's Spring-managed `Drizzql` bean and the same
tenant/project/task domain as the standalone demo.

Start PostgreSQL and configure:

```bash
export DRIZZQL_DATABASE_URL=jdbc:postgresql://localhost:5432/drizzql
export DRIZZQL_DATABASE_USER=drizzql
export DRIZZQL_DATABASE_PASSWORD=drizzql
../mvnw spring-boot:run
```

Flyway applies and seeds two tenants with identical local IDs. Read either
tenant's graph:

```bash
curl http://localhost:8080/tenants/alpha/projects
curl http://localhost:8080/tenants/beta/projects
```

The nested read uses one root SELECT and one batched SELECT per requested
relationship inside the Spring transaction.
