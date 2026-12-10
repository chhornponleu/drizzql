package dev.drizzql.demo.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class TaskRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void createsAndReadsATaskThroughPublicApi() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("demo.sqlite"));
        try (var connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE tasks (
                      id INTEGER PRIMARY KEY AUTOINCREMENT,
                      title TEXT NOT NULL,
                      status TEXT NOT NULL
                    )
                    """);
        }
        TaskRepository repository = new TaskRepository(new Drizzql(dataSource, Dialects.SQLITE));

        Task created = repository.create("first task");

        assertEquals(created, repository.read(created.id()).orElseThrow());
    }
}
