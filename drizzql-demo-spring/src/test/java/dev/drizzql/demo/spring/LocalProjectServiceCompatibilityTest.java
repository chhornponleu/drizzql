package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@Tag("compatibility")
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DRIZZQL_SPRING_POSTGRES_URL", matches = ".+")
final class LocalProjectServiceCompatibilityTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> System.getenv("DRIZZQL_SPRING_POSTGRES_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault(
                        "DRIZZQL_SPRING_POSTGRES_USER",
                        System.getenv().getOrDefault("DRIZZQL_POSTGRES_USER", "postgres")));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault(
                        "DRIZZQL_SPRING_POSTGRES_PASSWORD",
                        System.getenv().getOrDefault("DRIZZQL_POSTGRES_PASSWORD", "")));
    }

    @Autowired
    ProjectService service;

    @Test
    void flywayMigrationsSeedAnIsolatedNestedGraph() {
        List<ProjectGraph.ProjectView> alpha = service.readProjects("alpha");
        List<ProjectGraph.ProjectView> beta = service.readProjects("beta");

        assertEquals(List.of("Alpha roadmap"), alpha.stream().map(ProjectGraph.ProjectView::name).toList());
        assertEquals(List.of("Ship core RC"), alpha.getFirst().tasks().stream()
                .map(ProjectGraph.TaskView::title).toList());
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
    void reopensTheSameSeededDatabaseWithoutLosingTheGraph() {
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(
                TaskTrackerSpringApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.datasource.url="
                                + System.getenv("DRIZZQL_SPRING_POSTGRES_URL"),
                        "--spring.datasource.username="
                                + System.getenv().getOrDefault(
                                        "DRIZZQL_SPRING_POSTGRES_USER",
                                        System.getenv().getOrDefault(
                                                "DRIZZQL_POSTGRES_USER", "postgres")),
                        "--spring.datasource.password="
                                + System.getenv().getOrDefault(
                                        "DRIZZQL_SPRING_POSTGRES_PASSWORD",
                                        System.getenv().getOrDefault(
                                                "DRIZZQL_POSTGRES_PASSWORD", "")))
                ) {
            ProjectService restartedService = restarted.getBean(ProjectService.class);
            assertEquals("Alice", restartedService.readProjects("alpha")
                    .getFirst().tasks().getFirst().assignee().name());
        }
    }
}
