# Standalone demo

The SQLite/Javalin demo creates and reads tasks through a focused
`TaskRepository` backed by `DrizzqlRepository<Task>`.

```bash
../mvnw exec:java -Dexec.mainClass=dev.drizzql.demo.core.TaskTrackerApplication
```

The server defaults to port 7070 and `drizzql-demo.sqlite`. Create a task with
plain-text request body and then read it:

```bash
curl -X POST --data 'ship the first release' http://localhost:7070/tasks
curl http://localhost:7070/tasks/1
```

Override the file or port with `-Ddrizzql.database=...` and
`-Ddrizzql.port=...`.

The demo logs Drizzql SQL, elapsed milliseconds, and success at INFO under
`dev.drizzql.sql` without bind values.
Disable it with `-Dorg.slf4j.simpleLogger.log.dev.drizzql.sql=off`. See
[query logging](../docs/database-and-execution/sql-logging-and-metrics.md) for
custom logger configuration and data-sensitivity considerations.
