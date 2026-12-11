package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
final class DefaultStartupTest {
    private static final Path DATABASE = Path.of(
            System.getProperty("java.io.tmpdir"),
            "drizzql-default-startup-" + UUID.randomUUID() + ".sqlite");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DATABASE);
    }

    private final ProjectService service;
    private final TodoService todos;
    private final MockMvc mvc;
    private final JdbcTemplate jdbc;

    @Autowired
    DefaultStartupTest(ProjectService service, TodoService todos, MockMvc mvc, JdbcTemplate jdbc) {
        this.service = service;
        this.todos = todos;
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    @Test
    void startsWithSqliteAndServesTheSeededGraph() {
        assertEquals("Alice", service.readProjects("alpha")
                .getFirst().tasks().getFirst().assignee().name());
        assertEquals("Bob", service.readProjects("beta")
                .getFirst().tasks().getFirst().assignee().name());
    }

    @Test
    void exposesOpenApiAndScalarDocumentation() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Drizzql Spring Demo API"))
                .andExpect(jsonPath("$.paths['/tenants/{tenantId}/projects']").exists())
                .andExpect(jsonPath("$.paths['/tenants/{tenantId}/tasks'].post.summary")
                        .value("Create a task"))
                .andExpect(jsonPath("$.paths['/todos'].post.summary").value("Create a todo"))
                .andExpect(jsonPath("$.paths['/todos/{todoId}'].get.summary").value("Read a todo"))
                .andExpect(jsonPath("$.paths['/todos/{todoId}/notes'].post.summary")
                        .value("Add a note to a todo"));
        mvc.perform(get("/scalar/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Scalar.createApiReference")));
        mvc.perform(get("/scalar/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/scalar/index.html"));
        mvc.perform(get("/docs"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/scalar/index.html"));
    }

    @Test
    void supportsTenantFreeTodoCrud() throws Exception {
        String response = mvc.perform(post("/todos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Write usage docs"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Write usage docs"))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.notes").isEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long todoId = JsonPath.<Integer>read(response, "$.id").longValue();

        mvc.perform(post("/todos/" + todoId + "/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"First note"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.todoId").value(todoId))
                .andExpect(jsonPath("$.body").value("First note"));
        mvc.perform(post("/todo/" + todoId + "/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Second note"}
                                """))
                .andExpect(status().isCreated());
        mvc.perform(post("/todos/" + todoId + "/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":" "}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/todos/999999/notes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"body":"Missing todo"}
                                """))
                .andExpect(status().isNotFound());

        mvc.perform(get("/todo/" + todoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(todoId))
                .andExpect(jsonPath("$.title").value("Write usage docs"))
                .andExpect(jsonPath("$.notes[0].body").value("First note"))
                .andExpect(jsonPath("$.notes[1].body").value("Second note"));

        mvc.perform(post("/todo/" + todoId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"completed":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.notes[0].body").value("First note"));

        mvc.perform(get("/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(todoId))
                .andExpect(jsonPath("$[0].notes[1].body").value("Second note"));

        mvc.perform(delete("/todos/" + todoId))
                .andExpect(status().isNoContent());
        mvc.perform(get("/todos/" + todoId))
                .andExpect(status().isNotFound());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM todo_notes WHERE todo_id = ?",
                Integer.class, todoId));
    }

    @Test
    void logsTodoQueriesWithoutBindValues(CapturedOutput output) {
        String secret = "private-note-for-log-test";
        Todo todo = todos.create(new CreateTodoRequest("logging test"));
        todos.addNote(todo.id(), new CreateTodoNoteRequest(secret)).orElseThrow();
        assertEquals(secret, todos.get(todo.id()).orElseThrow().notes().getFirst().body());
        todos.delete(todo.id());
        assertTrue(output.getAll().contains("SQL: INSERT"));
        assertTrue(output.getAll().contains("SQL: SELECT"));
        assertTrue(output.getAll().contains("todo_notes"));
        assertTrue(output.getAll().matches("(?s).*SQL: SELECT[^\\n]*\\[duration=\\d+\\.\\d{3} ms, success=true\\].*"));
        assertFalse(output.getAll().contains(secret));
    }

    @AfterAll
    static void removeDatabase() throws Exception {
        Files.deleteIfExists(DATABASE);
    }
}
