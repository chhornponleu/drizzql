package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.drizzql.jdbc.Drizzql;
import dev.drizzql.sql.Dialects;
import java.nio.file.Path;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

final class ProjectServiceRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void repositoryGraphKeepsTenantIsolationAndNestedRelations() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + directory.resolve("projects.sqlite"));
        dataSource.setEnforceForeignKeys(true);
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration/sqlite")
                .load()
                .migrate();
        Drizzql db = new Drizzql(dataSource, Dialects.SQLITE);
        ProjectService projects = new ProjectService(
                new ProjectRepository(db),
                new ProjectTaskRepository(db));

        List<ProjectGraph.ProjectView> alpha = projects.readProjects("alpha");
        List<ProjectGraph.ProjectView> beta = projects.readProjects("beta");

        assertEquals(
                List.of("Alpha roadmap"),
                alpha.stream().map(ProjectGraph.ProjectView::name).toList());
        assertTrue(alpha.getFirst().tasks().stream()
                .anyMatch(task -> task.title().equals("Ship core RC")));
        assertEquals("Alice", alpha.getFirst().tasks().getFirst().assignee().name());
        assertEquals(List.of("Alice"),
                alpha.getFirst().members().stream().map(ProjectGraph.User::name).toList());
        assertEquals(List.of("Review beta scope"),
                beta.getFirst().tasks().stream().map(ProjectGraph.TaskView::title).toList());
        assertEquals(List.of("Bob"), beta.getFirst().members().stream()
                .map(ProjectGraph.User::name).toList());

        long id = projects.createTask(
                "alpha",
                new ProjectGraph.CreateTask(1, "Repository task", 1L));
        assertTrue(projects.readProjects("alpha").getFirst().tasks().stream()
                .anyMatch(task -> task.id() == id
                        && task.title().equals("Repository task")));
    }
}
