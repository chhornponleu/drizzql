package dev.drizzql.demo.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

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
final class DefaultStartupTest {
    private static final Path DATABASE = Path.of(
            System.getProperty("java.io.tmpdir"),
            "drizzql-default-startup-" + UUID.randomUUID() + ".sqlite");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + DATABASE);
    }

    private final ProjectService service;
    private final MockMvc mvc;

    @Autowired
    DefaultStartupTest(ProjectService service, MockMvc mvc) {
        this.service = service;
        this.mvc = mvc;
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
                .andExpect(jsonPath("$.paths['/todos/{todoId}'].get.summary").value("Read a todo"));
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
                .andReturn()
                .getResponse()
                .getContentAsString();
        long todoId = JsonPath.<Integer>read(response, "$.id").longValue();

        mvc.perform(get("/todo/" + todoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(todoId))
                .andExpect(jsonPath("$.title").value("Write usage docs"));

        mvc.perform(post("/todo/" + todoId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"completed":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        mvc.perform(get("/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(todoId));

        mvc.perform(delete("/todos/" + todoId))
                .andExpect(status().isNoContent());
        mvc.perform(get("/todos/" + todoId))
                .andExpect(status().isNotFound());
    }

    @AfterAll
    static void removeDatabase() throws Exception {
        Files.deleteIfExists(DATABASE);
    }
}
