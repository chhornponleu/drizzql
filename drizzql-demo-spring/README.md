# Spring demo

The Spring demo uses the starter's Spring-managed `Drizzql` bean to serve a
tenant-free todo and note API. By default it starts with a persistent SQLite
database, so it can be launched directly from an IDE:

```bash
../mvnw spring-boot:run
```

Flyway creates `drizzql-demo-spring.sqlite`. To use PostgreSQL instead,
activate the `postgresql` profile:

```bash
export DRIZZQL_DATABASE_URL=jdbc:postgresql://localhost:5432/drizzql
export DRIZZQL_DATABASE_USER=drizzql
export DRIZZQL_DATABASE_PASSWORD=drizzql
../mvnw spring-boot:run -Dspring-boot.run.profiles=postgresql
```

The todo API is available below `/todos`:

```bash
curl http://localhost:8080/todos
curl -H 'Content-Type: application/json' \
  -d '{"title":"Write usage docs"}' \
  http://localhost:8080/todos
curl -H 'Content-Type: application/json' \
  -d '{"body":"Include relationship examples"}' \
  http://localhost:8080/todos/1/notes
curl http://localhost:8080/todos/1
curl -X POST -H 'Content-Type: application/json' \
  -d '{"completed":true}' \
  http://localhost:8080/todos/1
curl -X DELETE http://localhost:8080/todos/1
```

`PUT /todos/{todoId}` is also available for updates.
Todo list and detail responses include `notes` in ID order, or an empty list.
[`TodoService.java`](src/main/java/dev/drizzql/demo/spring/TodoService.java)
uses injected todo/note repositories. It loads notes with
`.with(TodoRelations.NOTES)` in a single batched relation query.
Deleting a todo deletes its notes.

## Query logging

The demo logs Drizzql SQL, elapsed milliseconds, and success at INFO under
`dev.drizzql.sql`, without bind values.
Set `logging.level.dev.drizzql.sql=OFF` to disable it. See
[query logging](../docs/database-and-execution/sql-logging-and-metrics.md) for
custom logger configuration and data-sensitivity considerations.

## API documentation

- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Scalar UI: `http://localhost:8080/scalar/` (or `/scalar/index.html`)
- Short redirect: `http://localhost:8080/docs`
