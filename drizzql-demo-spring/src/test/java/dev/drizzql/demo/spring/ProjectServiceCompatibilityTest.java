package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Tag("compatibility")
@Testcontainers
@SpringBootTest(properties = "spring.profiles.active=postgresql")
@DisabledIfEnvironmentVariable(named = "DRIZZQL_SPRING_POSTGRES_URL", matches = ".+")
final class ProjectServiceCompatibilityTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17.12")
                    .withDatabaseName("drizzql")
                    .withUsername("drizzql")
                    .withPassword("drizzql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    ProjectService service;

    @Autowired
    TodoService todos;

    @Test
    void flywayMigrationsSeedAnIsolatedNestedGraph() {
        List<ProjectGraph.ProjectView> alpha = service.readProjects("alpha");
        List<ProjectGraph.ProjectView> beta = service.readProjects("beta");

        assertEquals(List.of("Alpha roadmap"), alpha.stream().map(ProjectGraph.ProjectView::name).toList());
        assertTrue(alpha.getFirst().tasks().stream()
                .map(ProjectGraph.TaskView::title)
                .anyMatch("Ship core RC"::equals));
        assertEquals("Alice", alpha.getFirst().tasks().getFirst().assignee().name());
        assertEquals(List.of("Review beta scope"), beta.getFirst().tasks().stream()
                .map(ProjectGraph.TaskView::title).toList());
        assertEquals("Bob", beta.getFirst().tasks().getFirst().assignee().name());
    }

    @Test
    void createsThroughSpringManagedTransaction() {
        long id = service.createTask(
                "alpha",
                new ProjectGraph.CreateTask(1, "new alpha task", 1L));

        assertEquals(
                true,
                service.readProjects("alpha").getFirst().tasks().stream()
                        .anyMatch(task -> task.id() == id && task.title().equals("new alpha task")));
    }

    @Test
    void supportsTenantFreeTodoCrud() {
        Todo created = todos.create(new CreateTodoRequest("PostgreSQL todo"));
        TodoNote note = todos.addNote(created.id(), new CreateTodoNoteRequest("PostgreSQL note")).orElseThrow();
        Todo updated = todos.update(
                created.id(),
                new UpdateTodoRequest("Updated PostgreSQL todo", true)).orElseThrow();

        assertEquals(new Todo(created.id(), "Updated PostgreSQL todo", true, List.of(note)), updated);
        assertEquals(List.of(note), todos.get(created.id()).orElseThrow().notes());
        assertEquals(true, todos.delete(created.id()));
        assertEquals(true, todos.get(created.id()).isEmpty());
    }

    @Test
    void reopensTheSameSeededDatabaseWithoutLosingTheGraph() {
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(
                TaskTrackerSpringApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.profiles.active=postgresql",
                        "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username=" + POSTGRES.getUsername(),
                        "--spring.datasource.password=" + POSTGRES.getPassword())) {
            ProjectService restartedService = restarted.getBean(ProjectService.class);
            assertEquals("Alice", restartedService.readProjects("alpha")
                    .getFirst().tasks().getFirst().assignee().name());
        }
    }
}
