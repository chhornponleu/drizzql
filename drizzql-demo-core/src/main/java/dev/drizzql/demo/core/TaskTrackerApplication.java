package dev.drizzql.demo.core;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.sqlite.SQLiteDataSource;

public final class TaskTrackerApplication {
    private final Javalin server;

    public TaskTrackerApplication(Path databasePath) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + databasePath);
        dataSource.setEnforceForeignKeys(true);
        migrate(dataSource);
        TaskRepository repository = new TaskRepository(new Drizzql(dataSource, Dialects.SQLITE));
        server = Javalin.create()
                .post("/tasks", context -> createTask(context, repository))
                .get("/tasks/{id}", context -> readTask(context, repository));
    }

    public static void main(String[] args) {
        Path database = Path.of(System.getProperty(
                "drizzql.database",
                "drizzql-demo.sqlite"));
        int port = Integer.getInteger("drizzql.port", 7070);
        new TaskTrackerApplication(database).start(port);
    }

    public void start(int port) {
        server.start(port);
    }

    public void stop() {
        server.stop();
    }

    private static void createTask(Context context, TaskRepository repository) {
        Task task = repository.create(context.body());
        context.status(HttpStatus.CREATED).contentType("application/json").result(toJson(task));
    }

    private static void readTask(Context context, TaskRepository repository) {
        long id = Long.parseLong(context.pathParam("id"));
        repository.read(id)
                .ifPresentOrElse(
                        task -> context.contentType("application/json").result(toJson(task)),
                        () -> context.status(HttpStatus.NOT_FOUND));
    }

    private static String toJson(Task task) {
        return "{\"id\":" + task.id()
                + ",\"title\":\"" + escapeJson(task.title())
                + "\",\"status\":\"" + task.status().name() + "\"}";
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private static void migrate(SQLiteDataSource dataSource) {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }
}
