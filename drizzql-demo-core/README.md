# Standalone demo

The SQLite/Javalin demo creates a task and reads it back through Drizzql's
public query and transaction APIs.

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
